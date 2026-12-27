package com.example

import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import com.example.data.model.EntertainmentContentType
import com.example.data.repository.FirestoreQuotaGuard
import com.example.data.repository.IptvRepository
import com.example.data.seed.BundledEntertainmentCatalog
import com.example.data.seed.CatalogSeeder
import com.example.data.seed.WorldCountriesCatalog
import com.example.ui.screens.entertainment.computeForwardSeekPositionMs
import com.example.ui.screens.entertainment.mapVodPlaybackError
import com.example.ui.screens.entertainment.resolveValidDurationMs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FirestoreQuotaAndVodPlayerTest {

    @After
    fun tearDown() {
        FirestoreQuotaGuard.clockMs = { System.currentTimeMillis() }
        FirestoreQuotaGuard.allowManualRetry()
    }

    @Test
    fun quotaGuard_detectsResourceExhaustedAndPausesUntilNextUtcReset() {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(2026, Calendar.DECEMBER, 25, 6, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val fixedNow = cal.timeInMillis
        FirestoreQuotaGuard.clockMs = { fixedNow }

        val nestedErr = RuntimeException(
            "wrapper",
            IllegalStateException("RESOURCE_EXHAUSTED: Quota limit exceeded. Free daily read units per project.")
        )
        assertTrue(FirestoreQuotaGuard.isQuotaExceededError(nestedErr))
        assertFalse(FirestoreQuotaGuard.isQuotaExceededError(IllegalArgumentException("bad input")))

        val status = FirestoreQuotaGuard.tripQuotaPause(nestedErr.cause!!.message!!, "list:channels")
        assertTrue(status.isPaused)
        assertTrue(FirestoreQuotaGuard.isPaused())
        assertTrue(status.userFriendlyMessage(fixedNow).contains("RESOURCE_EXHAUSTED"))
        assertTrue(status.userFriendlyMessage(fixedNow).contains("2026-12-25 08:00 UTC"))
        assertEquals("2h 0m", status.remainingDurationLabel(fixedNow))

        // Advance clock past reset boundary -> automatically unpauses
        FirestoreQuotaGuard.clockMs = { status.nextRetryAfterMs + 1_000L }
        assertFalse(FirestoreQuotaGuard.isPaused())
    }

    @Test
    fun quotaGuard_afterEightUtc_schedulesNextDayReset() {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(2026, Calendar.DECEMBER, 25, 14, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val next = FirestoreQuotaGuard.computeNextQuotaResetEpochMs(cal.timeInMillis)
        val nextCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = next }
        assertEquals(26, nextCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(8, nextCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, nextCal.get(Calendar.MINUTE))
    }

    @Test
    fun repositoryDefaultRealtimeWindow_isBoundedForFreeTierQuota() {
        assertTrue(
            "DEFAULT_REALTIME_WINDOW must stay <= 300 to avoid burning free-tier daily reads",
            IptvRepository.DEFAULT_REALTIME_WINDOW <= 300L
        )
    }

    @Test
    fun resolveValidDurationMs_rejectsTimeUnsetAndNegative() {
        assertEquals(0L, resolveValidDurationMs(C.TIME_UNSET))
        assertEquals(0L, resolveValidDurationMs(-500L))
        assertEquals(0L, resolveValidDurationMs(0L))
        assertEquals(123_456L, resolveValidDurationMs(123_456L))
    }

    @Test
    fun mapVodPlaybackError_mapsHttpAndCodecErrorsClearly() {
        val http404 = PlaybackException(
            "bad status",
            IOException("Response code: 404"),
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
        )
        val http403 = PlaybackException(
            "bad status",
            IOException("Response code: 403"),
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
        )
        val timeout = PlaybackException(
            "timeout",
            IOException("timeout"),
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
        )
        val codec = PlaybackException(
            "unsupported",
            null,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
        )
        assertTrue(mapVodPlaybackError(http404).contains("404"))
        assertTrue(mapVodPlaybackError(http403).contains("403"))
        assertTrue(mapVodPlaybackError(timeout).contains("timed out", ignoreCase = true))
        assertTrue(mapVodPlaybackError(codec).contains("unsupported", ignoreCase = true))
    }

    @Test
    fun bundledCatalogCounts_areConsistentWithNoDuplicateIds() {
        val all = BundledEntertainmentCatalog.allMedia
        assertEquals(all.size, all.map { it.id }.toSet().size)
        assertEquals(28, all.size)
        assertEquals(15, all.count { it.contentType == EntertainmentContentType.MOVIE.value })
        assertEquals(3, all.count { it.contentType == EntertainmentContentType.SERIES.value })
        assertEquals(1, all.count { it.contentType == EntertainmentContentType.WEB_SERIES.value })
        assertEquals(6, all.count { it.contentType == EntertainmentContentType.CARTOON.value })
        assertEquals(3, all.count { it.contentType == EntertainmentContentType.ANIME.value })

        assertTrue(WorldCountriesCatalog.allCountries.size >= 199)
        assertEquals(
            WorldCountriesCatalog.allCountries.size,
            WorldCountriesCatalog.allCountries.map { it.code.uppercase() }.toSet().size
        )
        assertEquals(22, CatalogSeeder.defaultCategories.size)
    }

    @Test
    fun bundledCatalogQuery_strictlySeparatesCartoonsAnimeTvSeriesAndWebSeries() {
        val cartoons = BundledEntertainmentCatalog.query(
            EntertainmentContentType.CARTOON,
            com.example.data.model.MediaFilter(),
            pageSize = 50
        ).items
        assertEquals(6, cartoons.size)
        assertTrue(cartoons.none { it.contentType == EntertainmentContentType.ANIME.value })

        val anime = BundledEntertainmentCatalog.query(
            EntertainmentContentType.ANIME,
            com.example.data.model.MediaFilter(),
            pageSize = 50
        ).items
        assertEquals(3, anime.size)
        assertTrue(anime.all { it.contentType == EntertainmentContentType.ANIME.value })

        val tvSeries = BundledEntertainmentCatalog.query(
            EntertainmentContentType.SERIES,
            com.example.data.model.MediaFilter(),
            pageSize = 50
        ).items
        assertEquals(3, tvSeries.size)
        assertTrue(tvSeries.all { it.contentType == EntertainmentContentType.SERIES.value })

        val webSeries = BundledEntertainmentCatalog.query(
            EntertainmentContentType.WEB_SERIES,
            com.example.data.model.MediaFilter(),
            pageSize = 50
        ).items
        assertEquals(1, webSeries.size)
        assertEquals("ser_sherlock_holmes", webSeries.first().id)
        assertEquals(EntertainmentContentType.WEB_SERIES.value, webSeries.first().contentType)
    }

    @Test
    fun globalAuditReport_includesWebSeriesSeparatelyAndRedactsTmdbKeys() {
        val report = com.example.data.model.EntertainmentDomainHelpers.generateGlobalContentAuditReport(
            channels = emptyList(),
            mediaItems = BundledEntertainmentCatalog.allMedia,
            episodesByMediaId = BundledEntertainmentCatalog.episodesByMediaId,
            tmdbConfigured = false
        )
        assertEquals(15, report.moviesAudit.totalItems)
        assertEquals(3, report.seriesAudit.totalItems)
        assertEquals(1, report.webSeriesAudit.totalItems)
        assertEquals(6, report.cartoonsAudit.totalItems)
        assertEquals(3, report.animeAudit.totalItems)
        assertEquals(28, report.totalMediaItems)
        assertEquals(1, report.webSeriesAudit.playableItems)
        assertEquals(4, report.webSeriesAudit.episodesCount)

        val redacted = com.example.data.network.TmdbMetadataService.redactCredentials(
            "https://api.themoviedb.org/3/movie/123?api_key=SECRET12345&page=1"
        )
        assertTrue(!redacted.contains("SECRET12345"))
        assertTrue(redacted.contains("api_key=***"))
    }

    @Test
    fun computeForwardSeekPositionMs_handlesZeroDurationWithoutJumpingBackToZero() {
        // When duration is unknown (0), seeking forward +10s from 25s must advance to 35s, never reset to 0!
        assertEquals(35_000L, computeForwardSeekPositionMs(currentPositionMs = 25_000L, durationMs = 0L))
        assertEquals(10_000L, computeForwardSeekPositionMs(currentPositionMs = -500L, durationMs = 0L))
        // When duration is known, clamp strictly to durationMs
        assertEquals(30_000L, computeForwardSeekPositionMs(currentPositionMs = 25_000L, durationMs = 30_000L))
        assertEquals(20_000L, computeForwardSeekPositionMs(currentPositionMs = 10_000L, durationMs = 60_000L))
    }

    @Test
    fun firestoreRules_allowWebSeriesAcrossAllMediaAndUserValidators() {
        val candidates = listOf(
            java.io.File("../firestore.rules"),
            java.io.File("firestore.rules")
        )
        val rulesFile = candidates.firstOrNull { it.exists() }
        assertTrue("firestore.rules must exist on disk for parity check", rulesFile != null)
        val rulesText = rulesFile!!.readText()
        val expectedAllowlist = "data.contentType in ['movie', 'series', 'web_series', 'cartoon', 'anime']"
        val occurrences = rulesText.split(expectedAllowlist).size - 1
        assertEquals(
            "Expected web_series in all 4 Firestore rules validators (mediaItems, mediaWatchlist, playbackProgress, recentlyViewed)",
            4,
            occurrences
        )
    }

    @Test
    fun bundledCartoonAndAnimeLists_preserveMediaFormSeparation() {
        val cartoonMovies = BundledEntertainmentCatalog.cartoonsAndAnime.filter { it.mediaForm.equals("standalone", true) }
        val cartoonSeries = BundledEntertainmentCatalog.cartoonsAndAnime.filter { it.mediaForm.equals("episodic", true) }
        assertEquals(BundledEntertainmentCatalog.cartoonsAndAnime.size, cartoonMovies.size + cartoonSeries.size)
        assertTrue(cartoonMovies.none { it.contentType == EntertainmentContentType.ANIME.value })
        assertTrue(cartoonSeries.none { it.contentType == EntertainmentContentType.ANIME.value })

        val animeMovies = BundledEntertainmentCatalog.anime.filter { it.mediaForm.equals("standalone", true) }
        val animeSeries = BundledEntertainmentCatalog.anime.filter { it.mediaForm.equals("episodic", true) }
        assertEquals(BundledEntertainmentCatalog.anime.size, animeMovies.size + animeSeries.size)
        assertTrue(animeMovies.all { it.contentType == EntertainmentContentType.ANIME.value })
        assertTrue(animeSeries.all { it.contentType == EntertainmentContentType.ANIME.value })
    }
}
