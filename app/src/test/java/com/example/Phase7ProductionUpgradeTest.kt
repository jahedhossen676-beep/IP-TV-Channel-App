package com.example

import com.example.data.local.ChannelCatalogDatabase
import com.example.data.local.LocalChannelCatalogRepository
import com.example.data.model.Channel
import com.example.data.model.ChannelStatus
import com.example.data.model.PlaybackMethod
import com.example.data.network.GlobalChannelSyncService
import com.example.data.network.StreamHealthCheckResult
import com.example.data.repository.FirestoreQuotaGuard
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class Phase7ProductionUpgradeTest {

    private lateinit var db: ChannelCatalogDatabase
    private lateinit var repo: LocalChannelCatalogRepository

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        db = ChannelCatalogDatabase.createInMemory(context)
        repo = LocalChannelCatalogRepository(db.channelDao())
        FirestoreQuotaGuard.allowManualRetry()
    }

    @After
    fun tearDown() {
        db.close()
        FirestoreQuotaGuard.allowManualRetry()
    }

    @Test
    fun `integrity audit reports real duplicate urls, invalid urls, expired, temp unavailable, and logo counts`() = runTest {
        val seed = listOf(
            Channel(
                id = "bd_ok",
                name = "BD Working TV",
                logoUrl = "https://cdn.example.com/bd.png",
                countryCode = "BD",
                countryName = "Bangladesh",
                category = "News",
                language = "Bengali",
                streamUrl = "https://stream.example.com/live1.m3u8",
                status = ChannelStatus.ACTIVE.value,
                healthStatus = "healthy",
                streamVerified = true
            ),
            Channel(
                id = "bd_dup_url",
                name = "BD Mirror Name",
                logoUrl = "http://legacy.example.com/bd2.png",
                countryCode = "BD",
                countryName = "Bangladesh",
                category = "News",
                language = "Bengali",
                streamUrl = "https://stream.example.com/live1.m3u8",
                status = ChannelStatus.PENDING_STREAM.value,
                healthStatus = "unknown"
            ),
            Channel(
                id = "in_expired",
                name = "India Expired",
                logoUrl = "",
                countryCode = "IN",
                countryName = "India",
                category = "Movies",
                language = "Hindi",
                streamUrl = "https://stream.example.com/dead.m3u8",
                status = ChannelStatus.BROKEN.value,
                healthStatus = "http_404",
                isPermanentError = true
            ),
            Channel(
                id = "us_temp",
                name = "US Timeout",
                logoUrl = "https://cdn.example.com/us.png",
                countryCode = "US",
                countryName = "United States",
                category = "Sports",
                language = "English",
                streamUrl = "https://stream.example.com/slow.m3u8",
                status = ChannelStatus.BROKEN.value,
                healthStatus = "timeout"
            ),
            Channel(
                id = "gb_invalid",
                name = "UK Invalid",
                logoUrl = "",
                countryCode = "GB",
                countryName = "United Kingdom",
                category = "Music",
                language = "English",
                streamUrl = "ftp://invalid.example.com/stream",
                status = ChannelStatus.INVALID_URL.value,
                healthStatus = "invalid_url",
                isPermanentError = true
            ),
            Channel(
                id = "fr_meta",
                name = "France Metadata Only",
                logoUrl = "https://cdn.example.com/fr.png",
                countryCode = "FR",
                countryName = "France",
                category = "News",
                language = "French",
                streamUrl = "",
                status = ChannelStatus.PENDING_STREAM.value,
                healthStatus = "metadata_only"
            )
        )

        repo.upsertChannelsLosslessly(seed, skipDuplicates = false, preserveExistingRecords = false)

        val audit = repo.runIntegrityAudit(null)
        assertEquals(6L, audit.totalUniqueChannels)
        assertEquals(1L, audit.verifiedWorkingStreams)
        assertEquals(1L, audit.duplicateStreamUrls)
        assertEquals(1L, audit.expiredOr404Streams)
        assertEquals(1L, audit.temporarilyUnavailableStreams)
        assertEquals(1L, audit.invalidUrlStreams)
        assertEquals(1L, audit.metadataOnlyChannels)
        assertEquals(3L, audit.httpsLogosCount)
        assertEquals(1L, audit.httpLogosCount)
        assertEquals(2L, audit.missingLogosCount)
        assertEquals(5, audit.totalCountries)
        assertEquals(4, audit.totalCategories)

        val metrics = repo.toCatalogMetrics(repo.readCurrentStatsDirectly())
        assertEquals("toCatalogMetrics must report real invalid URL count instead of 0", 1L, metrics.invalidUrlChannels)
    }

    @Test
    fun `metadata only channel is never promoted to working during health check application`() = runTest {
        val metaOnly = Channel(
            id = "meta_1",
            name = "Directory Only Channel",
            countryCode = "BD",
            countryName = "Bangladesh",
            category = "News",
            language = "Bengali",
            streamUrl = "",
            youtubeChannelId = "",
            youtubeVideoId = "",
            status = ChannelStatus.PENDING_STREAM.value,
            healthStatus = "metadata_only",
            streamVerified = false
        )
        repo.saveChannel(metaOnly)

        repo.applyHealthCheckResults(
            results = listOf(
                StreamHealthCheckResult(
                    channelId = "meta_1",
                    channelName = "Directory Only Channel",
                    isHealthy = true,
                    statusCategory = "healthy"
                )
            ),
            autoFlagBroken = true
        )

        val reloaded = repo.findById("meta_1")
        assertNotNull(reloaded)
        assertFalse(reloaded!!.streamVerified)
        assertEquals("metadata_only", reloaded.healthStatus)
        assertEquals(ChannelStatus.PENDING_STREAM.value, reloaded.status)
    }

    @Test
    fun `due health check queue skips permanent errors, metadata only, and recently checked channels`() = runTest {
        val now = System.currentTimeMillis()
        repo.upsertChannelsLosslessly(
            incoming = listOf(
                Channel(
                    id = "due_bd",
                    name = "BD Due",
                    countryCode = "BD",
                    countryName = "Bangladesh",
                    category = "News",
                    streamUrl = "https://stream.example.com/bd.m3u8",
                    lastCheckedMs = 0L
                ),
                Channel(
                    id = "fresh_in",
                    name = "IN Recent",
                    countryCode = "IN",
                    countryName = "India",
                    category = "News",
                    streamUrl = "https://stream.example.com/in.m3u8",
                    lastCheckedMs = now - 60_000L
                ),
                Channel(
                    id = "perm_404",
                    name = "Permanent 404",
                    countryCode = "US",
                    countryName = "United States",
                    category = "News",
                    streamUrl = "https://stream.example.com/dead.m3u8",
                    isPermanentError = true,
                    lastCheckedMs = 0L
                ),
                Channel(
                    id = "meta_only",
                    name = "Metadata Only",
                    countryCode = "BD",
                    countryName = "Bangladesh",
                    category = "News",
                    streamUrl = "",
                    lastCheckedMs = 0L
                )
            ),
            skipDuplicates = false,
            preserveExistingRecords = false
        )

        val due = repo.getChannelsDueForHealthCheck(minAgeMs = 6L * 60L * 60L * 1000L, limit = 10)
        assertEquals(1, due.size)
        assertEquals("due_bd", due.first().id)
    }

    @Test
    fun `lossless backup and restore preserves full channel metadata attributes`() = runTest {
        val original = Channel(
            id = "backup_ch_1",
            name = "Somoy News",
            logoUrl = "https://cdn.example.com/somoy.png",
            countryCode = "BD",
            countryName = "Bangladesh",
            countryFlag = "🇧🇩",
            category = "News",
            language = "Bengali",
            networkType = "National",
            description = "24x7 Bengali news channel",
            officialWebsite = "https://www.somoynews.tv",
            streamUrl = "https://cdn.example.com/somoy/live.m3u8",
            streamFormat = "HLS",
            playbackMethod = PlaybackMethod.DIRECT_HLS.value,
            status = ChannelStatus.ACTIVE.value,
            healthStatus = "healthy",
            isPermanentError = false,
            lastCheckedMs = 1_700_000_000_000L,
            lastSuccessfulPlaybackMs = 1_700_000_000_500L,
            source = "manual",
            duplicateKey = "bd_somoynews",
            streamVerified = true,
            featured = true,
            popular = true,
            trending = true,
            viewCount = 42_500L,
            accessType = "free",
            playbackType = "DIRECT_HLS"
        )
        repo.saveChannel(original)

        val snapshot = repo.createBackupSnapshot("Phase 7 full fidelity test")
        assertEquals(1, snapshot.channelCount)

        repo.deleteByIds(listOf(original.id))
        assertEquals(0L, repo.countAll())

        val restoreReport = repo.restoreBackupSnapshot(snapshot.backupId, overwriteExisting = true)
        assertEquals(1, restoreReport.imported)

        val restored = repo.findById(original.id)
        assertNotNull(restored)
        assertEquals("🇧🇩", restored!!.countryFlag)
        assertEquals("National", restored.networkType)
        assertEquals("24x7 Bengali news channel", restored.description)
        assertEquals(42_500L, restored.viewCount)
        assertTrue(restored.featured)
        assertTrue(restored.popular)
        assertTrue(restored.trending)
        assertTrue(restored.streamVerified)
        assertEquals(1_700_000_000_000L, restored.lastCheckedMs)
        assertEquals(1_700_000_000_500L, restored.lastSuccessfulPlaybackMs)
        assertEquals("free", restored.accessType)
        assertEquals("DIRECT_HLS", restored.playbackType)
    }

    @Test
    fun `firestore quota guard tracks session read count safely across pause and resume`() {
        val beforeReads = FirestoreQuotaGuard.status.value.sessionReadCount
        FirestoreQuotaGuard.recordReads(25, "channels_page")
        FirestoreQuotaGuard.recordReads(11, "catalog_metrics_aggregation")
        assertEquals(beforeReads + 36L, FirestoreQuotaGuard.status.value.sessionReadCount)

        FirestoreQuotaGuard.tripQuotaPause("RESOURCE_EXHAUSTED: test", "sync")
        assertTrue(FirestoreQuotaGuard.isPaused())
        assertEquals(beforeReads + 36L, FirestoreQuotaGuard.status.value.sessionReadCount)

        FirestoreQuotaGuard.allowManualRetry()
        assertFalse(FirestoreQuotaGuard.isPaused())
        assertEquals(beforeReads + 36L, FirestoreQuotaGuard.status.value.sessionReadCount)
    }

    @Test
    fun `sync service health probe cache starts empty and clears cleanly`() {
        val syncService = GlobalChannelSyncService()
        syncService.clearHealthProbeCache()
        assertEquals(0, syncService.healthProbeCacheSize())
    }
}
