package com.example

import com.example.data.local.ChannelCatalogDatabase
import com.example.data.local.LocalChannelCatalogRepository
import com.example.data.model.Channel
import com.example.data.model.ChannelStatus
import com.example.data.preferences.AppPreferences
import com.example.data.repository.IptvRepository
import com.example.data.seed.BundledCatalogAssetLoader
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase8AuditVerificationTest {

    private lateinit var db: ChannelCatalogDatabase
    private lateinit var localRepo: LocalChannelCatalogRepository
    private lateinit var prefs: AppPreferences

    @Before
    fun setUp() {
        val ctx = RuntimeEnvironment.getApplication()
        db = ChannelCatalogDatabase.createInMemory(ctx)
        localRepo = LocalChannelCatalogRepository(db.channelDao())
        prefs = AppPreferences(ctx)
    }

    @After
    fun tearDown() {
        runBlocking { prefs.clearCachedAdminUid() }
        db.close()
    }

    @Test
    fun `admin cache offline TTL expires stale non-bootstrap admin and clears cache`() {
        val now = 1_750_000_000_000L
        assertTrue(IptvRepository.isAdminCacheFresh(now - 60_000L, now))
        assertTrue(IptvRepository.isAdminCacheFresh(now - IptvRepository.ADMIN_CACHE_OFFLINE_TTL_MS, now))
        assertFalse(IptvRepository.isAdminCacheFresh(now - IptvRepository.ADMIN_CACHE_OFFLINE_TTL_MS - 1L, now))
        assertFalse(IptvRepository.isAdminCacheFresh(0L, now))
        assertFalse(IptvRepository.isAdminCacheFresh(now + 120_000L, now))

        // Fresh UID-matched cache retains hint during transient offline/timeout
        assertEquals(
            true to false,
            IptvRepository.resolveAdminDecision(
                isBootstrapAdmin = false,
                matchesCachedUid = true,
                serverResult = null,
                isCacheFresh = true
            )
        )
        // Expired cache MUST NOT grant permanent access and MUST clear stale cache
        assertEquals(
            false to true,
            IptvRepository.resolveAdminDecision(
                isBootstrapAdmin = false,
                matchesCachedUid = true,
                serverResult = null,
                isCacheFresh = false
            )
        )
        // Explicit server revocation always revokes and clears cache regardless of freshness
        assertEquals(
            false to true,
            IptvRepository.resolveAdminDecision(
                isBootstrapAdmin = false,
                matchesCachedUid = true,
                serverResult = false,
                isCacheFresh = true
            )
        )
    }

    @Test
    fun `app preferences stores and clears admin verification timestamp`() = runTest {
        assertEquals(0L, prefs.cachedAdminVerifiedAtMsFlow.first())
        val ts = System.currentTimeMillis()
        prefs.setCachedAdminUid("sec_admin_uid", verifiedAtMs = ts)
        assertEquals("sec_admin_uid", prefs.cachedAdminUidFlow.first())
        assertEquals(ts, prefs.cachedAdminVerifiedAtMsFlow.first())

        prefs.clearCachedAdminUid()
        assertEquals("", prefs.cachedAdminUidFlow.first())
        assertEquals(0L, prefs.cachedAdminVerifiedAtMsFlow.first())
    }

    @Test
    fun `room backup restore preserves logos verified metadata and skips overwrite by default`() = runTest {
        val original = Channel(
            id = "p8_ch_1",
            name = "Verified BD Channel",
            logoUrl = "https://cdn.example.com/logo.png",
            countryCode = "BD",
            countryName = "Bangladesh",
            category = "News TV",
            language = "Bengali",
            streamUrl = "https://cdn.example.com/live/bd.m3u8",
            status = ChannelStatus.ACTIVE.value,
            healthStatus = "healthy",
            streamVerified = true,
            source = "manual"
        )
        localRepo.upsertChannelsLosslessly(listOf(original))
        val backup = localRepo.createBackupSnapshot("Phase 8 audit backup")
        assertEquals(1, backup.channelCount)

        // Simulate accidental deletion
        localRepo.deleteByIds(listOf("p8_ch_1"))
        assertEquals(0L, localRepo.countAll())

        // Restore restores exact logo and verification flag
        localRepo.restoreBackupSnapshot(backup.backupId, overwriteExisting = false)
        val restored = localRepo.findById("p8_ch_1")
        assertNotNull(restored)
        assertEquals("https://cdn.example.com/logo.png", restored!!.logoUrl)
        assertTrue(restored.streamVerified)

        // Modify channel and ensure non-overwrite restore preserves the newer edit
        val edited = restored.copy(name = "Edited Name", logoUrl = "https://cdn.example.com/new.png")
        localRepo.saveChannel(edited)
        localRepo.restoreBackupSnapshot(backup.backupId, overwriteExisting = false)
        val kept = localRepo.findById("p8_ch_1")
        assertEquals("Edited Name", kept!!.name)
        assertEquals("https://cdn.example.com/new.png", kept.logoUrl)
    }

    @Test
    fun `exact full combined catalog breakdown audit`() = runTest {
        val ctx = RuntimeEnvironment.getApplication()
        val full = BundledCatalogAssetLoader.loadFullCombinedCatalog(ctx)
        val playable = full.count { it.isLivePlayable }
        val metaOnly = full.count { it.streamUrl.isBlank() && it.youtubeChannelId.isBlank() && it.youtubeVideoId.isBlank() }
        val broken = full.count { it.status == ChannelStatus.BROKEN.value }
        val authReq = full.count { it.status == ChannelStatus.AUTH_REQUIRED.value }
        val invalidUrl = full.count { it.status == ChannelStatus.INVALID_URL.value || it.healthStatus == "invalid_url" }
        val bdTotal = full.count { it.countryCode == "BD" }
        val bdPlayable = full.count { it.countryCode == "BD" && it.isLivePlayable }
        val inTotal = full.count { it.countryCode == "IN" }
        val inPlayable = full.count { it.countryCode == "IN" && it.isLivePlayable }
        val ytLive = full.count { it.playbackMethod == "YOUTUBE_EMBED" && it.isLivePlayable }
        val uniqueIds = full.map { it.id }.toSet().size
        val uniqueUrls = full.mapNotNull { it.streamUrl.trim().lowercase().takeIf(String::isNotEmpty) }.toSet().size
        val totalNonEmptyUrls = full.count { it.streamUrl.isNotBlank() }

        println(
            "PHASE8_CATALOG_AUDIT total=${full.size} uniqueIds=$uniqueIds playable=$playable " +
                "ytLive=$ytLive metaOnly=$metaOnly broken=$broken authReq=$authReq invalidUrl=$invalidUrl " +
                "nonEmptyUrls=$totalNonEmptyUrls uniqueUrls=$uniqueUrls " +
                "bdTotal=$bdTotal bdPlayable=$bdPlayable inTotal=$inTotal inPlayable=$inPlayable"
        )

        assertEquals(full.size, uniqueIds)
        assertTrue("Expected >= 9,000 cleaned live channels, got ${full.size}", full.size >= 9_000)
        assertEquals(full.size, playable)
        assertEquals(0, metaOnly)
        assertEquals(0, broken)
        assertEquals(0, authReq)
        assertEquals(0, invalidUrl)
    }
}
