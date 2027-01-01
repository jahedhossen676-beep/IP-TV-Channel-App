package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ChannelCatalogDatabase
import com.example.data.local.LocalChannelCatalogRepository
import com.example.data.model.Channel
import com.example.data.model.ChannelStatus
import com.example.data.network.StreamHealthCheckResult
import com.example.data.repository.ChannelExplorerFilter
import com.example.data.seed.BundledCatalogAssetLoader
import com.example.playback.PlaybackQuality
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase2ReliabilityAuditTest {

    private lateinit var db: ChannelCatalogDatabase
    private lateinit var repo: LocalChannelCatalogRepository

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, ChannelCatalogDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = LocalChannelCatalogRepository(db.channelDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun geoRestrictedAndTransientErrors_neverMarkActiveChannelsBroken() = runTest {
        val activeChannel = Channel(
            id = "ch_bd_1",
            name = "BTV World Test",
            countryCode = "BD",
            countryName = "Bangladesh",
            category = "News TV",
            streamUrl = "https://cdn.example.com/btv.m3u8",
            status = ChannelStatus.ACTIVE.value,
            streamVerified = true,
            healthStatus = "healthy"
        )
        val pendingChannel = Channel(
            id = "ch_in_1",
            name = "India Pending",
            countryCode = "IN",
            countryName = "India",
            category = "Entertainment TV",
            streamUrl = "https://cdn.example.com/in.m3u8",
            status = ChannelStatus.PENDING_STREAM.value,
            streamVerified = false,
            healthStatus = "unknown"
        )
        val deadChannel = Channel(
            id = "ch_pk_1",
            name = "Pakistan Dead 404",
            countryCode = "PK",
            countryName = "Pakistan",
            category = "News TV",
            streamUrl = "https://cdn.example.com/dead.m3u8",
            status = ChannelStatus.PENDING_STREAM.value,
            streamVerified = false,
            healthStatus = "unknown"
        )
        repo.upsertChannelsLosslessly(listOf(activeChannel, pendingChannel, deadChannel))

        repo.applyHealthCheckResults(
            results = listOf(
                StreamHealthCheckResult(
                    channelId = "ch_bd_1",
                    channelName = "BTV World Test",
                    isHealthy = false,
                    errorMessage = "HTTP 451 Unavailable For Legal Reasons (geo/region restricted)",
                    statusCategory = "region_restricted",
                    httpCode = 451,
                    isPermanent = false
                ),
                StreamHealthCheckResult(
                    channelId = "ch_in_1",
                    channelName = "India Pending",
                    isHealthy = false,
                    errorMessage = "Connection timeout",
                    statusCategory = "timeout",
                    isPermanent = false
                ),
                StreamHealthCheckResult(
                    channelId = "ch_pk_1",
                    channelName = "Pakistan Dead 404",
                    isHealthy = false,
                    errorMessage = "HTTP 404 Not Found",
                    statusCategory = "http_404",
                    httpCode = 404,
                    isPermanent = true
                )
            ),
            autoFlagBroken = true
        )

        val bd = repo.findById("ch_bd_1")!!
        assertTrue(bd.isRegionRestricted)
        assertEquals("GEO RESTRICTED", bd.advancedStatusLabel())
        assertEquals(ChannelStatus.ACTIVE.value, bd.status)
        assertFalse(bd.isPermanentError)

        val india = repo.findById("ch_in_1")!!
        assertEquals(ChannelStatus.PENDING_STREAM.value, india.status)
        assertEquals("timeout", india.healthStatus)
        assertFalse(india.isPermanentError)

        val pk = repo.findById("ch_pk_1")!!
        assertEquals(ChannelStatus.BROKEN.value, pk.status)
        assertEquals("http_404", pk.healthStatus)
        assertTrue(pk.isPermanentError)

        val geoFlagChannel = bd.copy(healthStatus = "geo_restricted", healthError = "")
        assertTrue(geoFlagChannel.isRegionRestricted)
    }

    @Test
    fun fullBundledCatalog_searchCountryCategoryAndPagination_haveZeroDuplicatesOrSkips() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val bundled = BundledCatalogAssetLoader.loadFullCombinedCatalog(ctx)
        assertTrue("Full cleaned live catalog must be >= 9,000 rows, got ${bundled.size}", bundled.size >= 9_000)

        repo.upsertChannelsLosslessly(bundled)
        val stats = repo.readCurrentStatsDirectly()
        assertTrue(stats.totalChannels >= 9_000L)
        assertEquals(0L, stats.metadataOnlyChannels)
        assertEquals(0L, stats.brokenUnavailableChannels)
        assertEquals(0L, stats.authRequiredChannels)
        assertEquals(stats.totalChannels, stats.availablePlayableChannels)
        assertTrue(stats.bdTotalCount >= 28)
        assertTrue(stats.inTotalCount >= 200)

        // Verify Bengali & English search for Bangladesh
        val enSearch = repo.searchPaged(ChannelExplorerFilter(nameQuery = "Bangladesh"), offset = 0, pageSize = 50)
        val bnSearch = repo.searchPaged(ChannelExplorerFilter(nameQuery = "বাংলাদেশ"), offset = 0, pageSize = 50)
        val enTotal = enSearch.totalMatchingLocal ?: 0
        val bnTotal = bnSearch.totalMatchingLocal ?: 0
        assertTrue("English Bangladesh search must return channels", enTotal > 0)
        assertTrue("Bengali বাংলাদেশ search must return channels", bnTotal > 0)
        assertEquals(enTotal, bnTotal)

        // Verify priority categories
        val kidsCount = repo.countMatching(ChannelExplorerFilter(category = "Kids TV"))
        val cartoonCount = repo.countMatching(ChannelExplorerFilter(category = "Cartoon TV"))
        val sportsCount = repo.countMatching(ChannelExplorerFilter(category = "Sports TV"))
        val newsCount = repo.countMatching(ChannelExplorerFilter(category = "News TV"))
        val entCount = repo.countMatching(ChannelExplorerFilter(category = "Entertainment TV"))
        val pkCount = repo.countMatching(ChannelExplorerFilter(countryCode = "PK"))
        val withUrlCount = db.openHelper.readableDatabase
            .query("SELECT COUNT(*) FROM channels WHERE TRIM(streamUrl) != ''").use {
                if (it.moveToFirst()) it.getLong(0) else 0L
            }
        println(
            "PHASE2_ROOM_METRICS|" +
                "total=${stats.totalChannels}|" +
                "withUrl=$withUrlCount|" +
                "available=${stats.availablePlayableChannels}|" +
                "verified=${stats.verifiedWorkingChannels}|" +
                "yt=${stats.youtubeLiveChannels}|" +
                "pending=${stats.pendingVerificationChannels}|" +
                "metaOnly=${stats.metadataOnlyChannels}|" +
                "broken=${stats.brokenUnavailableChannels}|" +
                "auth=${stats.authRequiredChannels}|" +
                "geo=${stats.geoRestrictedChannels}|" +
                "vod=${stats.vodOfflineChannels}|" +
                "disabled=${stats.disabledChannels}|" +
                "countries=${stats.countriesWithChannelsCount}|" +
                "categories=${stats.categoriesWithChannelsCount}|" +
                "bd=${stats.bdTotalCount}|" +
                "in=${stats.inTotalCount}|" +
                "pk=$pkCount|" +
                "enBd=$enTotal|bnBd=$bnTotal|" +
                "kids=$kidsCount|cartoon=$cartoonCount|sports=$sportsCount|news=$newsCount|ent=$entCount"
        )
        assertTrue("Kids TV count must be > 0", kidsCount > 0L)
        assertTrue("Cartoon TV count must be > 0", cartoonCount > 0L)
        assertTrue("Sports TV count must be > 0", sportsCount > 0L)
        assertTrue("News TV count must be > 0", newsCount > 0L)
        assertTrue("Entertainment TV count must be > 0", entCount > 0L)

        // Verify strict pagination across all BD channels (zero duplicates, zero missing rows)
        val totalBd = repo.countMatching(ChannelExplorerFilter(countryCode = "BD")).toInt()
        val collectedIds = ArrayList<String>(totalBd)
        var offset = 0
        while (offset < totalBd) {
            val page = repo.searchPaged(
                filter = ChannelExplorerFilter(countryCode = "BD"),
                offset = offset,
                pageSize = 25
            )
            if (page.items.isEmpty()) break
            collectedIds.addAll(page.items.map { it.id })
            offset = page.localOffsetCursor
        }
        assertEquals("Pagination must return exact BD total without skipping rows", totalBd, collectedIds.size)
        assertEquals("Pagination must return zero duplicate IDs", totalBd, collectedIds.toSet().size)

        // Verify Player MIME detection on HLS, DASH, MPEG-TS, and extensionless URLs
        assertEquals("application/x-mpegURL", PlaybackQuality.resolvePlaybackMimeType("https://cdn.example/live.m3u8", "HLS"))
        assertEquals("application/dash+xml", PlaybackQuality.resolvePlaybackMimeType("https://cdn.example/live.mpd", "DASH"))
        assertNull(PlaybackQuality.resolvePlaybackMimeType("https://cdn.example/live/stream.ts", "MPEG-TS"))
        assertNull(PlaybackQuality.resolvePlaybackMimeType("https://jmp2.uk/stvp-TEST", "HLS"))
    }
}
