package com.example

import com.example.data.model.ContentAvailabilityStatus
import com.example.data.model.EntertainmentContentType
import com.example.data.model.EntertainmentDomainHelpers
import com.example.data.model.EntertainmentMediaItem
import com.example.data.model.MediaDeleteDependencyReport
import com.example.data.model.MediaEpisode
import com.example.data.model.MediaFilter
import com.example.data.model.MediaPlaybackProgress
import com.example.data.model.MediaReviewStatus
import com.example.data.model.MediaSeason
import com.example.data.model.MediaSortOption
import com.example.data.model.MediaWatchlistItem
import com.example.data.model.RecentlyViewedMedia
import com.example.data.model.isEpisodic
import com.example.data.repository.EntertainmentRepositoryContract
import com.example.data.repository.MediaPageResult
import com.example.ui.navigation.AppRoutes
import com.example.ui.viewmodel.EntertainmentViewModel
import com.google.firebase.firestore.DocumentSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class EntertainmentPlatformUnitTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // ---- Domain Helper Tests ----

    @Test
    fun `availability strictly rejects missing or unsafe playback URLs`() {
        val noUrlMovie = EntertainmentMediaItem(
            id = "m1",
            displayTitle = "No URL Movie",
            contentType = EntertainmentContentType.MOVIE.value,
            mediaForm = "standalone",
            availabilityStatus = ContentAvailabilityStatus.AVAILABLE.value,
            authorizedPlaybackSource = ""
        )
        assertEquals(ContentAvailabilityStatus.SOURCE_MISSING, EntertainmentDomainHelpers.computeAvailability(noUrlMovie))
        assertFalse(EntertainmentDomainHelpers.isPlayableMedia(noUrlMovie))

        val jsUrlMovie = noUrlMovie.copy(authorizedPlaybackSource = "javascript:alert(1)")
        assertEquals(ContentAvailabilityStatus.SOURCE_MISSING, EntertainmentDomainHelpers.computeAvailability(jsUrlMovie))
        assertFalse(EntertainmentDomainHelpers.isPlayableMedia(jsUrlMovie))

        val validMovie = noUrlMovie.copy(authorizedPlaybackSource = "https://cdn.example.com/movie.mp4")
        assertEquals(ContentAvailabilityStatus.AVAILABLE, EntertainmentDomainHelpers.computeAvailability(validMovie))
        assertTrue(EntertainmentDomainHelpers.isPlayableMedia(validMovie))

        val archivedMovie = validMovie.copy(archived = true)
        assertEquals(ContentAvailabilityStatus.TEMPORARILY_UNAVAILABLE, EntertainmentDomainHelpers.computeAvailability(archivedMovie))
        assertFalse(EntertainmentDomainHelpers.isPlayableMedia(archivedMovie))

        val emptySeries = EntertainmentMediaItem(
            id = "s1",
            displayTitle = "Series Without Episodes",
            contentType = EntertainmentContentType.SERIES.value,
            mediaForm = "episodic",
            episodesCount = 0,
            availabilityStatus = ContentAvailabilityStatus.AVAILABLE.value
        )
        assertTrue(emptySeries.isEpisodic())
        assertEquals(ContentAvailabilityStatus.SOURCE_MISSING, EntertainmentDomainHelpers.computeAvailability(emptySeries))
    }

    @Test
    fun `episode availability and strict adjacent episode navigation never guess missing episodes`() {
        val ep1 = MediaEpisode(
            id = "s1e1",
            seriesContentId = "s1",
            seasonId = "s1",
            seasonNumber = 1,
            episodeNumber = 1,
            episodeTitle = "Ep 1",
            playbackUrl = "https://cdn.example.com/ep1.m3u8",
            availabilityStatus = ContentAvailabilityStatus.AVAILABLE.value
        )
        val ep3 = MediaEpisode(
            id = "s1e3",
            seriesContentId = "s1",
            seasonId = "s1",
            seasonNumber = 1,
            episodeNumber = 3,
            episodeTitle = "Ep 3",
            playbackUrl = "",
            availabilityStatus = ContentAvailabilityStatus.AVAILABLE.value
        )
        val epS2E1 = MediaEpisode(
            id = "s2e1",
            seriesContentId = "s1",
            seasonId = "s2",
            seasonNumber = 2,
            episodeNumber = 1,
            episodeTitle = "S2 Ep 1",
            playbackUrl = "https://cdn.example.com/s2e1.m3u8",
            availabilityStatus = ContentAvailabilityStatus.AVAILABLE.value
        )

        assertTrue(EntertainmentDomainHelpers.isPlayableEpisode(ep1))
        assertFalse(EntertainmentDomainHelpers.isPlayableEpisode(ep3))
        assertEquals(ContentAvailabilityStatus.SOURCE_MISSING, EntertainmentDomainHelpers.computeEpisodeAvailability(ep3))

        // Out-of-order input list must sort properly and return real adjacent records only
        val adjFirst = EntertainmentDomainHelpers.findAdjacentEpisodes(listOf(epS2E1, ep3, ep1), "s1e1")
        assertNull(adjFirst.previous)
        assertEquals("s1e3", adjFirst.next?.id)

        val adjMiddle = EntertainmentDomainHelpers.findAdjacentEpisodes(listOf(epS2E1, ep3, ep1), "s1e3")
        assertEquals("s1e1", adjMiddle.previous?.id)
        assertEquals("s2e1", adjMiddle.next?.id)

        val adjLast = EntertainmentDomainHelpers.findAdjacentEpisodes(listOf(epS2E1, ep3, ep1), "s2e1")
        assertEquals("s1e3", adjLast.previous?.id)
        assertNull(adjLast.next)

        val adjMissing = EntertainmentDomainHelpers.findAdjacentEpisodes(listOf(ep1), "does_not_exist")
        assertNull(adjMissing.previous)
        assertNull(adjMissing.next)
    }

    @Test
    fun `related media strictly uses shared real metadata and returns empty when none matches`() {
        val target = EntertainmentMediaItem(
            id = "t1",
            displayTitle = "Target Film",
            genre = "Sci-Fi",
            language = "English",
            country = "US"
        )
        val sameGenreAndLang = EntertainmentMediaItem(
            id = "c1",
            displayTitle = "Match Strong",
            contentType = EntertainmentContentType.SERIES.value,
            genre = "Sci-Fi",
            language = "English",
            country = "CA"
        )
        val sameCountryOnly = EntertainmentMediaItem(
            id = "c2",
            displayTitle = "Match Weak",
            contentType = EntertainmentContentType.CARTOON.value,
            genre = "Comedy",
            language = "Spanish",
            country = "US"
        )
        val archivedMatch = sameGenreAndLang.copy(id = "c3", archived = true)
        val unrelated = EntertainmentMediaItem(
            id = "c4",
            displayTitle = "No Match",
            genre = "Horror",
            language = "Japanese",
            country = "JP"
        )

        val related = EntertainmentDomainHelpers.computeRelatedMedia(
            target,
            listOf(target, unrelated, sameCountryOnly, archivedMatch, sameGenreAndLang)
        )
        assertEquals(listOf("c1", "c2"), related.map { it.id })

        val emptyTarget = EntertainmentMediaItem(id = "e0", displayTitle = "Blank Meta")
        assertTrue(EntertainmentDomainHelpers.computeRelatedMedia(emptyTarget, listOf(sameGenreAndLang)).isEmpty())
    }

    @Test
    fun `quality indicators, duplicate detection, client filtering, and duration formatting work accurately`() {
        val dupKey = EntertainmentDomainHelpers.buildDuplicateKey("movie", "The  Hero!!", 2024)
        assertEquals("movie__the_hero_2024", dupKey)

        val a = EntertainmentMediaItem(
            id = "a",
            displayTitle = "The Hero",
            contentType = "movie",
            mediaForm = "standalone",
            releaseYear = 2024,
            genre = "Action",
            country = "BD",
            language = "Bengali",
            posterUrl = "",
            description = "",
            authorizedPlaybackSource = "",
            reviewStatus = MediaReviewStatus.NEEDS_REVIEW.value
        )
        val b = a.copy(
            id = "b",
            displayTitle = "The Hero",
            posterUrl = "https://cdn.example.com/p.jpg",
            description = "Desc",
            authorizedPlaybackSource = "https://cdn.example.com/h.mp4",
            availabilityStatus = ContentAvailabilityStatus.AVAILABLE.value,
            reviewStatus = MediaReviewStatus.APPROVED.value
        )
        val c = EntertainmentMediaItem(
            id = "c",
            displayTitle = "Toon Kids",
            contentType = "cartoon",
            subCategory = "Animated Movies",
            mediaForm = "standalone",
            releaseYear = 2022,
            genre = "Animation",
            country = "JP",
            language = "Japanese",
            posterUrl = "https://cdn.example.com/c.jpg",
            description = "Cartoon",
            authorizedPlaybackSource = "https://cdn.example.com/c.mp4",
            availabilityStatus = ContentAvailabilityStatus.AVAILABLE.value,
            reviewStatus = MediaReviewStatus.APPROVED.value
        )

        val summary = EntertainmentDomainHelpers.computeQualitySummary(listOf(a, b, c))
        assertEquals(3, summary.totalItems)
        assertEquals(1, summary.missingPoster)
        assertEquals(1, summary.missingDescription)
        assertEquals(0, summary.missingReleaseYear)
        assertEquals(1, summary.missingSource)
        assertEquals(1, summary.needsReview)
        assertEquals(1, summary.duplicateGroups)

        val filtered = EntertainmentDomainHelpers.applyClientFilter(
            listOf(a, b, c),
            MediaFilter(country = "JP", subCategory = "Animated Movies", sortOption = MediaSortOption.YEAR_DESC)
        )
        assertEquals(listOf("c"), filtered.map { it.id })

        assertEquals("2:05", EntertainmentDomainHelpers.formatDuration(125_000L))
        assertEquals("1:01:05", EntertainmentDomainHelpers.formatDuration(3_665_000L))
    }

    @Test
    fun `dedicated navigation route builders encode ids cleanly`() {
        assertEquals("movies", AppRoutes.MOVIES)
        assertEquals("series", AppRoutes.SERIES)
        assertEquals("cartoons", AppRoutes.CARTOONS)
        assertEquals("watchlist", AppRoutes.WATCHLIST)
        assertEquals("media_detail/movie%201", AppRoutes.mediaDetail("movie 1"))
        assertEquals("vod_player/s1?episodeId=s1e2&pos=4500", AppRoutes.vodPlayer("s1", "s1e2", 4500L))
    }

    @Test
    fun `country matching handles iso codes and full country names plus cartoon_tv id resolution and credential redaction`() {
        assertTrue(EntertainmentDomainHelpers.countryMatches("Bangladesh", "BD"))
        assertTrue(EntertainmentDomainHelpers.countryMatches("BD", "Bangladesh"))
        assertTrue(EntertainmentDomainHelpers.countryMatches("South Korea", "KR"))
        assertFalse(EntertainmentDomainHelpers.countryMatches("Japan", "BD"))

        val vm = EntertainmentViewModel(repository = null)
        val parsedCartoonTv = vm.parseTmdbCompositeId("tmdb_cartoon_tv_99123")
        assertNotNull(parsedCartoonTv)
        assertEquals(EntertainmentContentType.CARTOON, parsedCartoonTv?.contentType)
        assertEquals(99123L, parsedCartoonTv?.tmdbId)
        assertEquals(true, parsedCartoonTv?.isTvOverride)

        val parsedCartoonMovie = vm.parseTmdbCompositeId("tmdb_cartoon_445")
        assertNotNull(parsedCartoonMovie)
        assertEquals(EntertainmentContentType.CARTOON, parsedCartoonMovie?.contentType)
        assertEquals(445L, parsedCartoonMovie?.tmdbId)
        assertNull(parsedCartoonMovie?.isTvOverride)

        val redactedTmdb = com.example.data.network.TmdbMetadataService.redactCredentials(
            "Failed to connect to https://api.themoviedb.org/3/search/movie?api_key=super_secret_123&query=dune"
        )
        assertFalse(redactedTmdb.contains("super_secret_123"))
        assertTrue(redactedTmdb.contains("api_key=***"))

        val redactedXtream = com.example.data.network.XtreamCodesService.redactCredentials(
            "HTTP 500 at http://provider.example/player_api.php?username=alice&password=secret_pw"
        )
        assertFalse(redactedXtream.contains("alice"))
        assertFalse(redactedXtream.contains("secret_pw"))
        assertTrue(redactedXtream.contains("username=***"))
        assertTrue(redactedXtream.contains("password=***"))
    }

    // ---- ViewModel Tests with Fake Repository ----

    @Test
    fun `EntertainmentViewModel handles loading, error retry, detail, watchlist, progress, and admin CRUD`() = runTest {
        val fakeRepo = FakeEntertainmentRepository()
        val sampleMovie = EntertainmentMediaItem(
            id = "m_alpha",
            contentId = "m_alpha",
            displayTitle = "Alpha Movie",
            titleLower = "alpha movie",
            contentType = EntertainmentContentType.MOVIE.value,
            mediaForm = "standalone",
            genre = "Drama",
            language = "Bengali",
            country = "BD",
            releaseYear = 2025,
            posterUrl = "https://cdn.example.com/a.jpg",
            description = "Real drama",
            authorizedPlaybackSource = "https://cdn.example.com/a.mp4",
            availabilityStatus = ContentAvailabilityStatus.AVAILABLE.value,
            reviewStatus = MediaReviewStatus.APPROVED.value
        )
        val sampleSeries = EntertainmentMediaItem(
            id = "s_beta",
            contentId = "s_beta",
            displayTitle = "Beta Drama",
            titleLower = "beta drama",
            contentType = EntertainmentContentType.SERIES.value,
            mediaForm = "episodic",
            genre = "Drama",
            language = "Bengali",
            country = "BD",
            releaseYear = 2024,
            seasonsCount = 1,
            episodesCount = 1,
            availabilityStatus = ContentAvailabilityStatus.AVAILABLE.value,
            reviewStatus = MediaReviewStatus.APPROVED.value
        )
        fakeRepo.seed(sampleMovie, sampleSeries)
        fakeRepo.seasonsByMedia["s_beta"] = mutableListOf(
            MediaSeason(id = "s1", seriesContentId = "s_beta", seasonNumber = 1, title = "Season 1", episodeCount = 1)
        )
        val ep1 = MediaEpisode(
            id = "s1e1",
            seriesContentId = "s_beta",
            seasonId = "s1",
            seasonNumber = 1,
            episodeNumber = 1,
            episodeTitle = "Episode One",
            playbackUrl = "https://cdn.example.com/b1.m3u8",
            availabilityStatus = ContentAvailabilityStatus.AVAILABLE.value
        )
        fakeRepo.episodesByMedia["s_beta"] = mutableListOf(ep1)

        val vm = EntertainmentViewModel(
            repository = fakeRepo,
            currentUserId = "uid_test",
            archiveSearchProvider = { _, _, _, _ ->
                com.example.data.network.InternetArchiveVodService.ArchiveLookupResult.Success(emptyList())
            }
        )

        // Error state + retry
        fakeRepo.nextError = RuntimeException("Network offline")
        vm.ensureLoaded(EntertainmentContentType.MOVIE)
        advanceUntilIdle()
        assertNotNull(vm.moviesState.value.errorMessage)
        assertTrue(vm.moviesState.value.items.isEmpty())

        fakeRepo.nextError = null
        vm.refresh(EntertainmentContentType.MOVIE)
        advanceUntilIdle()
        assertNull(vm.moviesState.value.errorMessage)
        assertEquals(listOf("m_alpha"), vm.moviesState.value.items.map { it.id })

        // Debounced search
        vm.updateFilter(EntertainmentContentType.MOVIE, MediaFilter(searchQuery = "nonexistent"), debounceMs = 200L)
        advanceTimeBy(250L)
        advanceUntilIdle()
        assertTrue(vm.moviesState.value.items.isEmpty())

        // Open detail records recentlyViewed separately and loads related metadata
        vm.openMediaDetail("s_beta")
        advanceUntilIdle()
        assertEquals("s_beta", vm.detailState.value.item?.id)
        assertEquals(1, vm.detailState.value.seasons.size)
        assertEquals(1, vm.detailState.value.episodes.size)
        assertEquals(listOf("m_alpha"), vm.detailState.value.relatedItems.map { it.id })
        assertTrue(fakeRepo.recentlyViewedFlow.value.any { it.mediaId == "s_beta" })

        // Watchlist toggle
        vm.toggleWatchlist(sampleMovie)
        advanceUntilIdle()
        assertTrue(fakeRepo.watchlistFlow.value.any { it.mediaId == "m_alpha" })

        // Save progress (50% = incomplete, 95% = completed)
        vm.saveProgress("s_beta", "series", "Beta Drama", "", ep1.playbackUrl, ep1, 50_000L, 100_000L)
        advanceUntilIdle()
        val p1 = fakeRepo.progressFlow.value.firstOrNull { it.progressId == "s_beta__s1e1" }
        assertNotNull(p1)
        assertFalse(p1!!.completed)

        vm.saveProgress("s_beta", "series", "Beta Drama", "", ep1.playbackUrl, ep1, 95_000L, 100_000L)
        advanceUntilIdle()
        val p2 = fakeRepo.progressFlow.value.firstOrNull { it.progressId == "s_beta__s1e1" }
        assertTrue(p2!!.completed)

        // Clear recently viewed leaves progress intact
        vm.clearRecentlyViewed()
        advanceUntilIdle()
        assertTrue(fakeRepo.recentlyViewedFlow.value.isEmpty())
        assertEquals(1, fakeRepo.progressFlow.value.size)

        // Admin catalog, duplicate blocking, archive & dependency report
        vm.loadAdminCatalog()
        advanceUntilIdle()
        assertEquals(2, vm.adminItems.value.size)

        var dupSaved = true
        vm.saveAdminMedia(sampleMovie.copy(id = ""), allowDuplicate = false) { dupSaved = it }
        advanceUntilIdle()
        assertFalse(dupSaved)

        var depReport: MediaDeleteDependencyReport? = null
        vm.checkDeleteDependencies("s_beta") { depReport = it }
        advanceUntilIdle()
        assertNotNull(depReport)
        assertTrue(depReport!!.hasDependencies)
        assertEquals(1, depReport!!.seasonsCount)
        assertEquals(1, depReport!!.episodesCount)

        vm.updateAdminReviewStatus("m_alpha", MediaReviewStatus.ARCHIVED, archived = true)
        advanceUntilIdle()
        assertTrue(fakeRepo.items["m_alpha"]!!.archived)
    }

    @Test
    fun `youtube id extraction and bundled catalog playback urls are valid and free of broken sample links`() {
        assertEquals("dQw4w9WgXcQ", EntertainmentDomainHelpers.extractYouTubeVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", EntertainmentDomainHelpers.extractYouTubeVideoId("https://youtu.be/dQw4w9WgXcQ?t=12"))
        assertEquals("dQw4w9WgXcQ", EntertainmentDomainHelpers.extractYouTubeVideoId("https://www.youtube.com/embed/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", EntertainmentDomainHelpers.extractYouTubeVideoId("https://www.youtube.com/shorts/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", EntertainmentDomainHelpers.extractYouTubeVideoId("https://www.youtube.com/live/dQw4w9WgXcQ"))
        assertNull(EntertainmentDomainHelpers.extractYouTubeVideoId("https://ftp.nluug.nl/pub/graphics/blender/demo/movies/ToS/tears_of_steel_720p.mov"))
        assertNull(EntertainmentDomainHelpers.extractYouTubeVideoId("javascript:youtube.com/watch?v=dQw4w9WgXcQ"))

        val forbiddenFragments = listOf(
            "commondatastorage.googleapis.com",
            "classic_cartoons_archive",
            "NightOfTheLivingDead1968",
            "Charade1963"
        )
        com.example.data.seed.BundledEntertainmentCatalog.allMedia.forEach { item ->
            assertTrue("Expected positive rating for ${item.id}", item.rating > 0.0)
            val urls = listOf(item.authorizedPlaybackSource, item.trailerUrl).filter { it.isNotBlank() }
            assertTrue("Expected at least one safe URL for ${item.id}", urls.any { EntertainmentDomainHelpers.isSafePlaybackUrl(it) })
            urls.forEach { url ->
                forbiddenFragments.forEach { bad ->
                    assertFalse("Broken URL fragment $bad found in ${item.id}: $url", url.contains(bad, ignoreCase = true))
                }
            }
        }
        com.example.data.seed.BundledEntertainmentCatalog.episodesByMediaId.values.flatten().forEach { ep ->
            assertTrue("Expected safe episode URL for ${ep.id}", EntertainmentDomainHelpers.isSafePlaybackUrl(ep.playbackUrl))
            forbiddenFragments.forEach { bad ->
                assertFalse("Broken URL fragment $bad found in episode ${ep.id}: ${ep.playbackUrl}", ep.playbackUrl.contains(bad, ignoreCase = true))
            }
        }
    }

    @Test
    fun `tmdb pagination bounds clamp to 500 pages and compute hasMorePages accurately`() {
        val page1 = com.example.data.network.TmdbMetadataService.TmdbLookupResult.Success(
            items = emptyList(),
            page = 1,
            totalPages = 1001,
            totalResults = 20001
        )
        assertEquals(com.example.data.network.TmdbMetadataService.TMDB_MAX_PAGE, page1.effectiveMaxPage)
        assertTrue(page1.hasMorePages)

        val page499 = page1.copy(page = 499)
        assertTrue(page499.hasMorePages)

        val page500 = page1.copy(page = 500)
        assertFalse(page500.hasMorePages)

        val singlePage = com.example.data.network.TmdbMetadataService.TmdbLookupResult.Success(
            items = emptyList(),
            page = 1,
            totalPages = 0,
            totalResults = 0
        )
        assertEquals(1, singlePage.effectiveMaxPage)
        assertFalse(singlePage.hasMorePages)
    }

    @Test
    fun `tmdb country codes and section categories cover all requested markets and genres`() {
        val svc = com.example.data.network.TmdbMetadataService
        val expectations = mapOf(
            "Bangladesh" to "BD",
            "India" to "IN",
            "South Korea" to "KR",
            "Turkey" to "TR",
            "Türkiye" to "TR",
            "United States" to "US",
            "United Kingdom" to "GB",
            "Japan" to "JP",
            "China" to "CN",
            "Thailand" to "TH",
            "Indonesia" to "ID",
            "UAE" to "AE",
            "Saudi Arabia" to "SA",
            "Egypt" to "EG",
            "Brazil" to "BR",
            "Mexico" to "MX",
            "Canada" to "CA",
            "Australia" to "AU",
            "Germany" to "DE",
            "Spain" to "ES",
            "Italy" to "IT"
        )
        expectations.forEach { (country, expectedIso) ->
            assertEquals("ISO mismatch for $country", expectedIso, svc.countryToIsoCode(country))
        }

        val movieCats = com.example.data.model.MovieCategories.all
        assertTrue(listOf("Action", "Comedy", "Horror", "Romance", "Thriller", "Adventure", "Science Fiction", "Drama", "Mystery", "Documentary", "Crime", "Family", "History").all { it in movieCats })

        val cartoonCats = com.example.data.model.CartoonCategories.all
        assertTrue(listOf("Animated Movies", "Cartoon Series", "Kids Animation", "Anime Movies", "Anime Series", "Popular Animation", "Trending Animation", "Trending Cartoons").all { it in cartoonCats })

        val webCats = com.example.data.model.WebSeriesCategories.all
        assertTrue(listOf("Korean Web Series", "Turkish Web Series", "Indian Web Series", "International Web Series", "Drama Series", "Action Series", "Comedy Series").all { it in webCats })

        val tvCats = com.example.data.model.TvSeriesCategories.all
        assertTrue(listOf("Popular TV Shows", "Trending TV Shows", "Top Rated Series", "Latest Series", "Drama Series", "Action Series", "Comedy Series").all { it in tvCats })
    }

    private class FakeEntertainmentRepository : EntertainmentRepositoryContract {
        val items = linkedMapOf<String, EntertainmentMediaItem>()
        val seasonsByMedia = mutableMapOf<String, MutableList<MediaSeason>>()
        val episodesByMedia = mutableMapOf<String, MutableList<MediaEpisode>>()
        val watchlistFlow = MutableStateFlow<List<MediaWatchlistItem>>(emptyList())
        val progressFlow = MutableStateFlow<List<MediaPlaybackProgress>>(emptyList())
        val recentlyViewedFlow = MutableStateFlow<List<RecentlyViewedMedia>>(emptyList())
        var nextError: Throwable? = null

        fun seed(vararg media: EntertainmentMediaItem) {
            media.forEach { items[it.id] = it }
        }

        override suspend fun queryMediaPage(
            contentType: EntertainmentContentType?,
            filter: MediaFilter,
            pageSize: Int,
            lastCursor: DocumentSnapshot?
        ): Result<MediaPageResult> {
            nextError?.let { return Result.failure(it) }
            val byType = items.values.filter {
                contentType == null || contentType == EntertainmentContentType.LIVE_TV ||
                    it.contentType.equals(contentType.value, ignoreCase = true)
            }
            val filtered = EntertainmentDomainHelpers.applyClientFilter(byType, filter)
            return Result.success(MediaPageResult(items = filtered.take(pageSize), hasMore = filtered.size > pageSize))
        }

        override suspend fun getMediaById(mediaId: String): Result<EntertainmentMediaItem?> =
            nextError?.let { Result.failure(it) } ?: Result.success(items[mediaId])

        override suspend fun fetchAllMediaForAdmin(limit: Int): Result<List<EntertainmentMediaItem>> =
            Result.success(items.values.take(limit))

        override suspend fun fetchRelatedMedia(target: EntertainmentMediaItem, maxItems: Int): Result<List<EntertainmentMediaItem>> =
            Result.success(EntertainmentDomainHelpers.computeRelatedMedia(target, items.values.toList(), maxItems))

        override suspend fun saveMediaItem(item: EntertainmentMediaItem, allowDuplicate: Boolean): Result<String> {
            val dupKey = EntertainmentDomainHelpers.buildDuplicateKey(item.contentType, item.displayTitle, item.releaseYear)
            if (item.id.isBlank() && !allowDuplicate && items.values.any {
                    EntertainmentDomainHelpers.buildDuplicateKey(it.contentType, it.displayTitle, it.releaseYear) == dupKey
                }
            ) {
                return Result.failure(IllegalStateException("Duplicate content already exists"))
            }
            val id = item.id.ifBlank { "id_${items.size + 1}" }
            items[id] = item.copy(id = id, contentId = id, duplicateKey = dupKey)
            return Result.success(id)
        }

        override suspend fun updateReviewStatus(mediaId: String, reviewStatus: MediaReviewStatus, archived: Boolean): Result<Unit> {
            val existing = items[mediaId] ?: return Result.failure(NoSuchElementException(mediaId))
            items[mediaId] = existing.copy(reviewStatus = reviewStatus.value, archived = archived)
            return Result.success(Unit)
        }

        override suspend fun checkDeleteDependencies(mediaId: String, userId: String?): Result<MediaDeleteDependencyReport> {
            val title = items[mediaId]?.displayTitle ?: mediaId
            return Result.success(
                MediaDeleteDependencyReport(
                    mediaId = mediaId,
                    title = title,
                    seasonsCount = seasonsByMedia[mediaId]?.size ?: 0,
                    episodesCount = episodesByMedia[mediaId]?.size ?: 0,
                    inCurrentWatchlist = watchlistFlow.value.any { it.mediaId == mediaId },
                    hasPlaybackProgress = progressFlow.value.any { it.mediaId == mediaId }
                )
            )
        }

        override suspend fun deleteMediaItem(mediaId: String): Result<Unit> {
            items.remove(mediaId)
            seasonsByMedia.remove(mediaId)
            episodesByMedia.remove(mediaId)
            return Result.success(Unit)
        }

        override suspend fun fetchSeasons(mediaId: String): Result<List<MediaSeason>> =
            Result.success(seasonsByMedia[mediaId].orEmpty())

        override suspend fun saveSeason(season: MediaSeason): Result<String> {
            val list = seasonsByMedia.getOrPut(season.seriesContentId) { mutableListOf() }
            val id = season.id.ifBlank { "s${season.seasonNumber}" }
            list.removeAll { it.id == id }
            list.add(season.copy(id = id))
            return Result.success(id)
        }

        override suspend fun deleteSeason(mediaId: String, seasonId: String): Result<Unit> {
            seasonsByMedia[mediaId]?.removeAll { it.id == seasonId }
            return Result.success(Unit)
        }

        override suspend fun fetchEpisodes(mediaId: String, seasonId: String?): Result<List<MediaEpisode>> {
            val all = episodesByMedia[mediaId].orEmpty()
            return Result.success(if (seasonId.isNullOrBlank()) all else all.filter { it.seasonId == seasonId })
        }

        override suspend fun saveEpisode(episode: MediaEpisode): Result<String> {
            val list = episodesByMedia.getOrPut(episode.seriesContentId) { mutableListOf() }
            val id = episode.id.ifBlank { "s${episode.seasonNumber}e${episode.episodeNumber}" }
            list.removeAll { it.id == id }
            list.add(episode.copy(id = id))
            return Result.success(id)
        }

        override suspend fun deleteEpisode(mediaId: String, episodeId: String): Result<Unit> {
            episodesByMedia[mediaId]?.removeAll { it.id == episodeId }
            return Result.success(Unit)
        }

        override fun observeWatchlist(userId: String): Flow<List<MediaWatchlistItem>> = watchlistFlow

        override suspend fun addToWatchlist(userId: String, item: EntertainmentMediaItem): Result<Unit> {
            val entry = MediaWatchlistItem(
                id = item.id,
                mediaId = item.id,
                contentType = item.contentType,
                title = item.displayTitle,
                posterUrl = item.posterUrl,
                availabilityStatus = item.availabilityStatus
            )
            watchlistFlow.value = watchlistFlow.value.filterNot { it.mediaId == item.id } + entry
            return Result.success(Unit)
        }

        override suspend fun removeFromWatchlist(userId: String, mediaId: String): Result<Unit> {
            watchlistFlow.value = watchlistFlow.value.filterNot { it.mediaId == mediaId }
            return Result.success(Unit)
        }

        override fun observePlaybackProgress(userId: String): Flow<List<MediaPlaybackProgress>> = progressFlow

        override suspend fun savePlaybackProgress(userId: String, progress: MediaPlaybackProgress): Result<Unit> {
            progressFlow.value = progressFlow.value.filterNot { it.progressId == progress.progressId } + progress
            return Result.success(Unit)
        }

        override suspend fun removePlaybackProgress(userId: String, progressId: String): Result<Unit> {
            progressFlow.value = progressFlow.value.filterNot { it.progressId == progressId }
            return Result.success(Unit)
        }

        override fun observeRecentlyViewed(userId: String): Flow<List<RecentlyViewedMedia>> = recentlyViewedFlow

        override suspend fun recordRecentlyViewed(userId: String, item: EntertainmentMediaItem): Result<Unit> {
            val entry = RecentlyViewedMedia(
                id = item.id,
                mediaId = item.id,
                contentType = item.contentType,
                title = item.displayTitle,
                posterUrl = item.posterUrl
            )
            recentlyViewedFlow.value = recentlyViewedFlow.value.filterNot { it.mediaId == item.id } + entry
            return Result.success(Unit)
        }

        override suspend fun clearRecentlyViewed(userId: String): Result<Unit> {
            recentlyViewedFlow.value = emptyList()
            return Result.success(Unit)
        }
    }
}
