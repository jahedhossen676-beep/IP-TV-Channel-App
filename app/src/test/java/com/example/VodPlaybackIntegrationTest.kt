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
import com.example.data.model.MediaSourceFormat
import com.example.data.model.MediaWatchlistItem
import com.example.data.model.RecentlyViewedMedia
import com.example.data.model.VodPlaybackMode
import com.example.data.network.VodSourceVerifier
import com.example.data.repository.EntertainmentRepositoryContract
import com.example.data.repository.MediaPageResult
import com.example.data.repository.VodProgressLocalStore
import com.example.ui.navigation.AppRoutes
import com.example.ui.screens.entertainment.computeForwardSeekPositionMs
import com.example.ui.screens.entertainment.nextFailoverSource
import com.example.ui.screens.entertainment.resolveValidDurationMs
import com.example.ui.screens.entertainment.resolveVodPlayerSources
import com.example.ui.viewmodel.EntertainmentViewModel
import com.google.firebase.firestore.DocumentSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
import org.robolectric.RuntimeEnvironment

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class VodPlaybackIntegrationTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // Scenario 1: Full Movie Playback Available (HLS/DASH/MP4 + Backups)
    @Test
    fun `scenario 1 - full movie resolves primary and unique backup sources across HLS DASH MP4`() {
        val movie = EntertainmentMediaItem(
            id = "tmdb_movie_550",
            tmdbId = 550L,
            displayTitle = "Fight Club",
            contentType = EntertainmentContentType.MOVIE.value,
            mediaForm = "standalone",
            authorizedPlaybackSource = "https://cdn.example.com/movies/550/master.m3u8",
            backupPlaybackSources = listOf(
                "https://cdn2.example.com/movies/550/manifest.mpd",
                "https://cdn3.example.com/movies/550/feature.mp4",
                "https://cdn.example.com/movies/550/master.m3u8" // duplicate should be deduped
            ),
            trailerUrl = "https://www.youtube.com/watch?v=qtRKdVHc-cE",
            availabilityStatus = ContentAvailabilityStatus.AVAILABLE.value
        )

        val resolved = resolveVodPlayerSources(
            mediaItem = movie,
            episode = null,
            playbackMode = VodPlaybackMode.FULL
        )
        assertEquals(3, resolved.size)
        assertEquals(MediaSourceFormat.HLS.value, resolved[0].format)
        assertTrue(resolved[0].isPrimary)
        assertEquals(MediaSourceFormat.DASH.value, resolved[1].format)
        assertEquals(MediaSourceFormat.MP4.value, resolved[2].format)
        assertFalse(resolved.any { it.url.contains("youtube.com") })

        // Selected backup source starts first while keeping primary available for failover
        val backupFirst = resolveVodPlayerSources(
            mediaItem = movie,
            episode = null,
            playbackMode = VodPlaybackMode.FULL,
            initialSourceUrl = "https://cdn2.example.com/movies/550/manifest.mpd"
        )
        assertEquals("https://cdn2.example.com/movies/550/manifest.mpd", backupFirst.first().url)
        assertEquals(3, backupFirst.size)
    }

    // Scenario 2: Movie Trailer Only (Strict separation - never pretend trailer is Full Movie)
    @Test
    fun `scenario 2 - trailer only movie never falls back to trailer in FULL mode`() {
        val tmdbMovie = EntertainmentMediaItem(
            id = "tmdb_movie_999",
            tmdbId = 999L,
            displayTitle = "Upcoming Feature",
            contentType = EntertainmentContentType.MOVIE.value,
            mediaForm = "standalone",
            authorizedPlaybackSource = "",
            backupPlaybackSources = emptyList(),
            trailerUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            availabilityStatus = ContentAvailabilityStatus.SOURCE_MISSING.value
        )

        assertEquals(ContentAvailabilityStatus.SOURCE_MISSING, EntertainmentDomainHelpers.computeAvailability(tmdbMovie))
        assertFalse(EntertainmentDomainHelpers.isPlayableMedia(tmdbMovie))
        assertTrue(EntertainmentDomainHelpers.hasDistinctTrailer(tmdbMovie))

        val fullSources = resolveVodPlayerSources(
            mediaItem = tmdbMovie,
            episode = null,
            playbackMode = VodPlaybackMode.FULL
        )
        assertTrue("FULL mode must return empty list when only trailer exists", fullSources.isEmpty())

        val trailerSources = resolveVodPlayerSources(
            mediaItem = tmdbMovie,
            episode = null,
            playbackMode = VodPlaybackMode.TRAILER
        )
        assertEquals(1, trailerSources.size)
        assertEquals(MediaSourceFormat.YOUTUBE.value, trailerSources.first().format)
    }

    // Scenario 3: TV Series & Web Series Episode Playback (Strict Episode Scope + Next/Prev)
    @Test
    fun `scenario 3 - series and web series episodes resolve strictly without parent fallback`() {
        val webSeries = EntertainmentMediaItem(
            id = "tmdb_web_series_1200",
            tmdbId = 1200L,
            displayTitle = "Dhaka Noir",
            contentType = EntertainmentContentType.WEB_SERIES.value,
            mediaForm = "episodic",
            authorizedPlaybackSource = "https://should-not-bleed.example.com/parent.m3u8",
            trailerUrl = "https://youtu.be/abc123xyz",
            episodesCount = 2,
            availabilityStatus = ContentAvailabilityStatus.AVAILABLE.value
        )
        val ep1 = MediaEpisode(
            id = "tmdb_1200_s1_e1",
            seriesContentId = webSeries.id,
            seasonNumber = 1,
            episodeNumber = 1,
            episodeTitle = "Pilot",
            playbackUrl = "https://cdn.example.com/series/1200/s1e1.m3u8",
            backupPlaybackSources = listOf("https://cdn2.example.com/series/1200/s1e1.mp4"),
            availabilityStatus = ContentAvailabilityStatus.AVAILABLE.value
        )
        val ep2Missing = MediaEpisode(
            id = "tmdb_1200_s1_e2",
            seriesContentId = webSeries.id,
            seasonNumber = 1,
            episodeNumber = 2,
            episodeTitle = "Episode Two",
            playbackUrl = "",
            availabilityStatus = ContentAvailabilityStatus.SOURCE_MISSING.value
        )

        val ep1Sources = resolveVodPlayerSources(webSeries, ep1, playbackMode = VodPlaybackMode.FULL)
        assertEquals(2, ep1Sources.size)
        assertEquals("https://cdn.example.com/series/1200/s1e1.m3u8", ep1Sources[0].url)

        val ep2Sources = resolveVodPlayerSources(webSeries, ep2Missing, playbackMode = VodPlaybackMode.FULL)
        assertTrue("Missing episode URL must NOT fall back to parent or trailer", ep2Sources.isEmpty())
        assertFalse(EntertainmentDomainHelpers.isPlayableEpisode(ep2Missing))
        assertTrue(EntertainmentDomainHelpers.isPlayableEpisode(ep1))

        val adj = EntertainmentDomainHelpers.findAdjacentEpisodes(listOf(ep2Missing, ep1), ep1.id)
        assertNull(adj.previous)
        assertEquals(ep2Missing.id, adj.next?.id)
    }

    // Scenario 4 & 5: Cartoon Section & Anime Section (Movie vs Series Disambiguation)
    @Test
    fun `scenario 4 and 5 - cartoon movie vs series and anime_movie vs anime series resolve accurately`() {
        val vm = EntertainmentViewModel(repository = null)

        val animeMovieParsed = vm.parseTmdbCompositeId("tmdb_anime_movie_129")
        assertNotNull(animeMovieParsed)
        assertEquals(EntertainmentContentType.ANIME, animeMovieParsed?.contentType)
        assertEquals(129L, animeMovieParsed?.tmdbId)
        assertEquals(false, animeMovieParsed?.isTvOverride)

        val animeSeriesParsed = vm.parseTmdbCompositeId("tmdb_anime_37854")
        assertNotNull(animeSeriesParsed)
        assertEquals(EntertainmentContentType.ANIME, animeSeriesParsed?.contentType)
        assertEquals(37854L, animeSeriesParsed?.tmdbId)
        assertNull(animeSeriesParsed?.isTvOverride)

        val cartoonMovie = EntertainmentMediaItem(
            id = "tmdb_cartoon_862",
            contentType = EntertainmentContentType.CARTOON.value,
            mediaForm = "standalone",
            authorizedPlaybackSource = "https://cdn.example.com/cartoons/862/film.mp4",
            availabilityStatus = ContentAvailabilityStatus.AVAILABLE.value
        )
        assertTrue(EntertainmentDomainHelpers.isPlayableMedia(cartoonMovie))
        assertEquals(1, EntertainmentDomainHelpers.resolveMediaFullSources(cartoonMovie).size)
    }

    // Scenario 6: Route Builders & Player Seek Helpers
    @Test
    fun `scenario 6 - vodPlayer route preserves compatibility and vodPlayerWithMode encodes mode and sourceUrl`() {
        assertEquals("vod_player/s1?episodeId=s1e2&pos=4500", AppRoutes.vodPlayer("s1", "s1e2", 4500L))
        val trailerRoute = AppRoutes.vodPlayerWithMode("m1", "", 0L, VodPlaybackMode.TRAILER, "")
        assertEquals("vod_player/m1?episodeId=&pos=0&mode=trailer&sourceUrl=", trailerRoute)

        assertEquals(20_000L, computeForwardSeekPositionMs(10_000L, 60_000L, 10_000L))
        assertEquals(60_000L, computeForwardSeekPositionMs(55_000L, 60_000L, 10_000L))
        assertEquals(0L, resolveValidDurationMs(-100L))
        assertEquals(120_000L, resolveValidDurationMs(120_000L))
    }

    // Scenario 7: Continue Watching (Guest Local Store + Auth + Trailer Exclusion)
    @Test
    fun `scenario 7 - continue watching persists in Guest store and excludes trailer playback`() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val store = VodProgressLocalStore(context)
        store.clear()

        val vm = EntertainmentViewModel(
            repository = null,
            currentUserId = "",
            localProgressStore = store
        )
        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.playbackProgress.collect()
        }
        advanceUntilIdle()

        // Watching Trailer must NOT record Continue Watching progress
        vm.saveProgress(
            mediaId = "tmdb_movie_550",
            contentType = EntertainmentContentType.MOVIE.value,
            title = "Fight Club",
            posterUrl = "https://img.example.com/550.jpg",
            playbackUrl = "https://www.youtube.com/watch?v=qtRKdVHc-cE",
            episode = null,
            positionMs = 30_000L,
            durationMs = 120_000L,
            playbackMode = VodPlaybackMode.TRAILER
        )
        advanceUntilIdle()
        assertTrue("Trailer progress must never enter Continue Watching", vm.playbackProgress.value.isEmpty())

        // Watching Full Movie MUST persist in Guest VodProgressLocalStore and survive reload
        vm.saveProgress(
            mediaId = "tmdb_movie_550",
            contentType = EntertainmentContentType.MOVIE.value,
            title = "Fight Club",
            posterUrl = "https://img.example.com/550.jpg",
            playbackUrl = "https://cdn.example.com/550.m3u8",
            episode = null,
            positionMs = 1_250_000L,
            durationMs = 7_200_000L,
            playbackMode = VodPlaybackMode.FULL
        )
        advanceUntilIdle()
        assertEquals(1, vm.playbackProgress.value.size)
        assertEquals(1_250_000L, vm.progressFor("tmdb_movie_550")?.positionMs)

        // Simulate app restart with fresh VodProgressLocalStore reading same SharedPreferences
        val reloadedStore = VodProgressLocalStore(context)
        assertEquals(1, reloadedStore.progress.value.size)
        assertEquals(1_250_000L, reloadedStore.progress.value.first().positionMs)
        store.clear()
        collectJob.cancel()
    }

    // Scenario 8 & 9: Probe Verification, TMDB Overlay Merge & Admin Source Binding / Removal
    @Test
    fun `scenario 8 and 9 - verifier validates manifests rejects html or youtube and admin binding overlays tmdb items`() = runTest {
        val hlsOk = VodSourceVerifier.evaluateProbeResponse(
            url = "https://cdn.example.com/movie/master.m3u8",
            httpCode = 200,
            contentTypeHeader = "application/vnd.apple.mpegurl",
            bodyPrefix = "#EXTM3U\n#EXT-X-VERSION:3"
        )
        assertTrue(hlsOk.isValidVideoSource)
        assertEquals(MediaSourceFormat.HLS, hlsOk.detectedFormat)

        val dashOk = VodSourceVerifier.evaluateProbeResponse(
            url = "https://cdn.example.com/movie/stream.mpd",
            httpCode = 200,
            contentTypeHeader = "application/dash+xml",
            bodyPrefix = "<MPD xmlns=\"urn:mpeg:dash:schema:mpd:2011\"></MPD>"
        )
        assertTrue(dashOk.isValidVideoSource)
        assertEquals(MediaSourceFormat.DASH, dashOk.detectedFormat)

        val mp4Ok = VodSourceVerifier.evaluateProbeResponse(
            url = "https://cdn.example.com/movie/film.mp4",
            httpCode = 206,
            contentTypeHeader = "video/mp4",
            bodyPrefix = "\u0000\u0000\u0000 ftypisom"
        )
        assertTrue(mp4Ok.isValidVideoSource)
        assertEquals(MediaSourceFormat.MP4, mp4Ok.detectedFormat)

        val htmlRejected = VodSourceVerifier.evaluateProbeResponse(
            url = "https://example.com/watch/123",
            httpCode = 200,
            contentTypeHeader = "text/html; charset=utf-8",
            bodyPrefix = "<!DOCTYPE html><html><body>Webpage</body></html>"
        )
        assertFalse(htmlRejected.isValidVideoSource)

        val http404Rejected = VodSourceVerifier.evaluateProbeResponse(
            url = "https://cdn.example.com/dead.m3u8",
            httpCode = 404,
            contentTypeHeader = "text/plain",
            bodyPrefix = "Not Found"
        )
        assertFalse(http404Rejected.isValidVideoSource)

        val ytRejectedForDirect = VodSourceVerifier.evaluateProbeResponse(
            url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            httpCode = 200,
            contentTypeHeader = "text/html",
            bodyPrefix = ""
        )
        assertFalse(ytRejectedForDirect.isValidVideoSource)
        assertEquals(MediaSourceFormat.YOUTUBE, ytRejectedForDirect.detectedFormat)

        // Admin binding onto TMDB metadata + episode cloud overlay merge + removeInvalidSource
        val fakeRepo = FakeVodRepo()
        val vm = EntertainmentViewModel(repository = fakeRepo, currentUserId = "admin1")

        val tmdbItem = EntertainmentMediaItem(
            id = "tmdb_movie_777",
            tmdbId = 777L,
            displayTitle = "Interstellar",
            posterUrl = "https://image.tmdb.org/t/p/w500/poster.jpg",
            trailerUrl = "https://www.youtube.com/watch?v=zSWdZVtXT7E",
            contentType = EntertainmentContentType.MOVIE.value,
            mediaForm = "standalone",
            availabilityStatus = ContentAvailabilityStatus.SOURCE_MISSING.value
        )

        var bindOk = false
        vm.bindPlaybackSourceToMedia(
            item = tmdbItem,
            primaryUrl = "https://cdn.example.com/777/primary.m3u8",
            backupUrls = listOf("https://cdn2.example.com/777/backup.mp4")
        ) { bindOk = it }
        advanceUntilIdle()
        assertTrue(bindOk)

        val mergedList = vm.overlayCatalogSources(listOf(tmdbItem), fakeRepo.items.values.toList())
        assertEquals(1, mergedList.size)
        assertEquals(ContentAvailabilityStatus.AVAILABLE.value, mergedList.first().availabilityStatus)
        assertEquals("https://image.tmdb.org/t/p/w500/poster.jpg", mergedList.first().posterUrl)
        assertEquals(2, EntertainmentDomainHelpers.resolveMediaFullSources(mergedList.first()).size)

        var removeOk = false
        vm.removeInvalidMediaSource(tmdbItem) { removeOk = it }
        advanceUntilIdle()
        assertTrue(removeOk)
        val afterRemove = fakeRepo.items[tmdbItem.id]
        assertNotNull(afterRemove)
        assertEquals("", afterRemove?.authorizedPlaybackSource)
        assertTrue(afterRemove?.backupPlaybackSources.isNullOrEmpty())
        assertEquals(ContentAvailabilityStatus.SOURCE_MISSING.value, afterRemove?.availabilityStatus)

        // Episode cloud overlay merge preserves TMDB titles while binding video URLs
        val tmdbEp = MediaEpisode(
            id = "tmdb_888_s1_e1",
            seriesContentId = "tmdb_series_888",
            seasonNumber = 1,
            episodeNumber = 1,
            episodeTitle = "TMDB Pilot Title",
            thumbnailUrl = "https://image.tmdb.org/t/p/w300/ep1.jpg"
        )
        val cloudEp = MediaEpisode(
            id = "custom_s1e1",
            seriesContentId = "tmdb_series_888",
            seasonNumber = 1,
            episodeNumber = 1,
            playbackUrl = "https://cdn.example.com/888/s1e1.m3u8",
            backupPlaybackSources = listOf("https://cdn2.example.com/888/s1e1.mp4"),
            availabilityStatus = ContentAvailabilityStatus.AVAILABLE.value
        )
        val mergedEps = vm.mergeTmdbEpisodesWithCloudOverrides(listOf(tmdbEp), listOf(cloudEp))
        assertEquals(1, mergedEps.size)
        assertEquals("TMDB Pilot Title", mergedEps.first().episodeTitle)
        assertEquals("https://cdn.example.com/888/s1e1.m3u8", mergedEps.first().playbackUrl)
        assertEquals(1, mergedEps.first().backupPlaybackSources.size)
        assertEquals(ContentAvailabilityStatus.AVAILABLE.value, mergedEps.first().availabilityStatus)
    }

    // Scenario 10: Multi-Source Failover & Offline File Preference
    @Test
    fun `scenario 10 - multi source failover advances cleanly through backups and prefers completed offline file`() {
        val movie = EntertainmentMediaItem(
            id = "m_failover",
            displayTitle = "Multi Server Film",
            contentType = EntertainmentContentType.MOVIE.value,
            mediaForm = "standalone",
            authorizedPlaybackSource = "https://server1.example.com/stream.m3u8",
            backupPlaybackSources = listOf(
                "https://server2.example.com/stream.mpd",
                "https://server3.example.com/stream.mp4"
            ),
            availabilityStatus = ContentAvailabilityStatus.AVAILABLE.value
        )
        val sources = resolveVodPlayerSources(
            mediaItem = movie,
            episode = null,
            offlineFilePath = "/data/user/0/com.example/files/offline/m_failover.mp4",
            playbackMode = VodPlaybackMode.FULL
        )
        assertEquals(4, sources.size)
        assertEquals("/data/user/0/com.example/files/offline/m_failover.mp4", sources[0].url)

        val remoteOnly = EntertainmentDomainHelpers.resolveMediaFullSources(movie)
        val backup1 = nextFailoverSource(remoteOnly, setOf("https://server1.example.com/stream.m3u8"))
        assertEquals("https://server2.example.com/stream.mpd", backup1?.url)

        val backup2 = nextFailoverSource(
            remoteOnly,
            setOf("https://server1.example.com/stream.m3u8", "https://server2.example.com/stream.mpd")
        )
        assertEquals("https://server3.example.com/stream.mp4", backup2?.url)

        val exhausted = nextFailoverSource(
            remoteOnly,
            setOf(
                "https://server1.example.com/stream.m3u8",
                "https://server2.example.com/stream.mpd",
                "https://server3.example.com/stream.mp4"
            )
        )
        assertNull(exhausted)
    }

    private class FakeVodRepo : EntertainmentRepositoryContract {
        val items = linkedMapOf<String, EntertainmentMediaItem>()
        val seasonsByMedia = mutableMapOf<String, MutableList<MediaSeason>>()
        val episodesByMedia = mutableMapOf<String, MutableList<MediaEpisode>>()
        val watchlistFlow = MutableStateFlow<List<MediaWatchlistItem>>(emptyList())
        val progressFlow = MutableStateFlow<List<MediaPlaybackProgress>>(emptyList())
        val recentlyViewedFlow = MutableStateFlow<List<RecentlyViewedMedia>>(emptyList())

        override fun observeNonArchivedMediaFlow(limit: Int): Flow<List<EntertainmentMediaItem>> =
            MutableStateFlow(items.values.filter { !it.archived }.take(limit))

        override suspend fun queryMediaPage(
            contentType: EntertainmentContentType?,
            filter: MediaFilter,
            pageSize: Int,
            lastCursor: DocumentSnapshot?
        ): Result<MediaPageResult> {
            val filtered = items.values.filter { !it.archived && (contentType == null || it.contentType == contentType.value) }
            return Result.success(MediaPageResult(items = filtered.take(pageSize), hasMore = false))
        }

        override suspend fun fetchAllMediaForAdmin(limit: Int): Result<List<EntertainmentMediaItem>> =
            Result.success(items.values.toList())

        override suspend fun getMediaById(mediaId: String): Result<EntertainmentMediaItem?> =
            Result.success(items[mediaId])

        override suspend fun fetchRelatedMedia(target: EntertainmentMediaItem, maxItems: Int): Result<List<EntertainmentMediaItem>> =
            Result.success(emptyList())

        override suspend fun saveMediaItem(item: EntertainmentMediaItem, allowDuplicate: Boolean): Result<String> {
            val id = item.id.ifBlank { "id_${items.size + 1}" }
            items[id] = item.copy(id = id, contentId = id)
            return Result.success(id)
        }

        override suspend fun updateReviewStatus(mediaId: String, reviewStatus: MediaReviewStatus, archived: Boolean): Result<Unit> =
            Result.success(Unit)

        override suspend fun checkDeleteDependencies(mediaId: String, userId: String?): Result<MediaDeleteDependencyReport> =
            Result.success(MediaDeleteDependencyReport(mediaId = mediaId, title = items[mediaId]?.displayTitle.orEmpty()))

        override suspend fun deleteMediaItem(mediaId: String): Result<Unit> {
            items.remove(mediaId)
            return Result.success(Unit)
        }

        override suspend fun removeInvalidMediaSource(mediaId: String): Result<Unit> {
            val existing = items[mediaId] ?: return Result.failure(NoSuchElementException(mediaId))
            items[mediaId] = existing.copy(
                authorizedPlaybackSource = "",
                backupPlaybackSources = emptyList(),
                availabilityStatus = ContentAvailabilityStatus.SOURCE_MISSING.value
            )
            return Result.success(Unit)
        }

        override suspend fun fetchSeasons(mediaId: String): Result<List<MediaSeason>> =
            Result.success(seasonsByMedia[mediaId].orEmpty())

        override suspend fun saveSeason(season: MediaSeason): Result<String> = Result.success("s${season.seasonNumber}")

        override suspend fun deleteSeason(mediaId: String, seasonId: String): Result<Unit> = Result.success(Unit)

        override suspend fun fetchEpisodes(mediaId: String, seasonId: String?): Result<List<MediaEpisode>> =
            Result.success(episodesByMedia[mediaId].orEmpty())

        override suspend fun saveEpisode(episode: MediaEpisode): Result<String> {
            val list = episodesByMedia.getOrPut(episode.seriesContentId) { mutableListOf() }
            val id = episode.id.ifBlank { "s${episode.seasonNumber}e${episode.episodeNumber}" }
            list.removeAll { it.id == id }
            list.add(episode.copy(id = id))
            return Result.success(id)
        }

        override suspend fun deleteEpisode(mediaId: String, episodeId: String): Result<Unit> = Result.success(Unit)

        override suspend fun removeInvalidEpisodeSource(mediaId: String, episodeId: String): Result<Unit> {
            val list = episodesByMedia[mediaId] ?: return Result.success(Unit)
            val idx = list.indexOfFirst { it.id == episodeId }
            if (idx >= 0) {
                list[idx] = list[idx].copy(
                    playbackUrl = "",
                    backupPlaybackSources = emptyList(),
                    availabilityStatus = ContentAvailabilityStatus.SOURCE_MISSING.value
                )
            }
            return Result.success(Unit)
        }

        override fun observeWatchlist(userId: String): Flow<List<MediaWatchlistItem>> = watchlistFlow
        override suspend fun addToWatchlist(userId: String, item: EntertainmentMediaItem): Result<Unit> = Result.success(Unit)
        override suspend fun removeFromWatchlist(userId: String, mediaId: String): Result<Unit> = Result.success(Unit)
        override fun observePlaybackProgress(userId: String): Flow<List<MediaPlaybackProgress>> = progressFlow
        override suspend fun savePlaybackProgress(userId: String, progress: MediaPlaybackProgress): Result<Unit> {
            progressFlow.value = progressFlow.value.filterNot { it.progressId == progress.progressId } + progress
            return Result.success(Unit)
        }
        override suspend fun removePlaybackProgress(userId: String, progressId: String): Result<Unit> = Result.success(Unit)
        override fun observeRecentlyViewed(userId: String): Flow<List<RecentlyViewedMedia>> = recentlyViewedFlow
        override suspend fun recordRecentlyViewed(userId: String, item: EntertainmentMediaItem): Result<Unit> = Result.success(Unit)
        override suspend fun clearRecentlyViewed(userId: String): Result<Unit> = Result.success(Unit)
    }
}
