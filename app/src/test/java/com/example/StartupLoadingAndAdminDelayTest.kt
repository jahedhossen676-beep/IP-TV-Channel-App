package com.example

import com.example.data.local.ChannelCatalogDatabase
import com.example.data.local.LocalChannelCatalogRepository
import com.example.data.model.Channel
import com.example.data.model.ChannelStatus
import com.example.data.preferences.AppPreferences
import com.example.data.repository.IptvRepository
import com.example.data.seed.BundledCatalogAssetLoader
import com.example.data.seed.CatalogSeeder
import com.example.data.model.UiState
import com.example.ui.viewmodel.GuestViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class StartupLoadingAndAdminDelayTest {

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
        runBlocking {
            prefs.clearCachedAdminUid()
            prefs.saveCachedCatalogCounts(0L, 0L)
        }
        db.close()
    }

    @Test
    fun `bootstrap admin email check requires verified email and exact match`() {
        assertTrue(IptvRepository.isVerifiedBootstrapEmail("jahedhossen676@gmail.com", true))
        assertTrue(IptvRepository.isVerifiedBootstrapEmail("  JAHEDHOSSEN676@GMAIL.COM ", true))
        assertFalse(IptvRepository.isVerifiedBootstrapEmail("jahedhossen676@gmail.com", false))
        assertFalse(IptvRepository.isVerifiedBootstrapEmail("other@gmail.com", true))
        assertFalse(IptvRepository.isVerifiedBootstrapEmail("", true))
    }

    @Test
    fun `admin startup policy handles cache match, timeout, revocation, and different uid safely`() {
        // Verified bootstrap admin is always granted immediately without clearing cache
        assertEquals(true to false, IptvRepository.resolveAdminDecision(isBootstrapAdmin = true, matchesCachedUid = false, serverResult = null))
        assertEquals(true to false, IptvRepository.resolveAdminDecision(isBootstrapAdmin = true, matchesCachedUid = false, serverResult = false))

        // Secondary admin with matching UID keeps access during offline/timeout (null), revoked on explicit false
        assertEquals(true to false, IptvRepository.resolveAdminDecision(isBootstrapAdmin = false, matchesCachedUid = true, serverResult = null))
        assertEquals(false to true, IptvRepository.resolveAdminDecision(isBootstrapAdmin = false, matchesCachedUid = true, serverResult = false))
        assertEquals(true to false, IptvRepository.resolveAdminDecision(isBootstrapAdmin = false, matchesCachedUid = true, serverResult = true))

        // Different or normal user NEVER gets cached admin privilege, even on timeout
        assertEquals(false to false, IptvRepository.resolveAdminDecision(isBootstrapAdmin = false, matchesCachedUid = false, serverResult = null))
        assertEquals(false to false, IptvRepository.resolveAdminDecision(isBootstrapAdmin = false, matchesCachedUid = false, serverResult = false))
        // Server explicitly confirming new secondary admin grants access
        assertEquals(true to false, IptvRepository.resolveAdminDecision(isBootstrapAdmin = false, matchesCachedUid = false, serverResult = true))
    }

    @Test
    fun `app preferences persists and clears uid scoped admin cache and clamps catalog counts`() = runTest {
        assertEquals("", prefs.cachedAdminUidFlow.first())

        prefs.setCachedAdminUid("  admin_uid_123  ")
        assertEquals("admin_uid_123", prefs.cachedAdminUidFlow.first())

        prefs.clearCachedAdminUid()
        assertEquals("", prefs.cachedAdminUidFlow.first())

        prefs.saveCachedCatalogCounts(totalChannels = 30344L, playableChannels = 10402L)
        assertEquals(30344L to 10402L, prefs.cachedCatalogCountsFlow.first())

        // Clamp playable <= total and non-negative
        prefs.saveCachedCatalogCounts(totalChannels = 100L, playableChannels = 500L)
        assertEquals(100L to 100L, prefs.cachedCatalogCountsFlow.first())
        prefs.saveCachedCatalogCounts(totalChannels = -5L, playableChannels = -2L)
        assertEquals(0L to 0L, prefs.cachedCatalogCountsFlow.first())
    }

    @Test
    fun `guest viewmodel eagerly reads full room stats and expands startup slice beyond 850`() = runBlocking {
        val sample = (1..2100).map { idx ->
            Channel(
                id = "startup_ch_$idx",
                name = "Channel $idx",
                countryCode = "BD",
                countryName = "Bangladesh",
                category = "News",
                language = "Bengali",
                streamUrl = "https://stream.example.com/live/$idx.m3u8",
                status = ChannelStatus.ACTIVE.value,
                healthStatus = "healthy",
                streamVerified = true
            )
        }
        localRepo.upsertChannelsLosslessly(sample, skipDuplicates = true, preserveExistingRecords = true)

        val vm = GuestViewModel(
            preferences = prefs,
            localCatalogRepository = localRepo,
            localSeedRunner = null
        )

        val deadline = System.currentTimeMillis() + 15_000L
        while (System.currentTimeMillis() < deadline) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            if (vm.localCatalogStats.value.totalChannels == 2100L &&
                vm.cachedCatalogCounts.value.first == 2100L &&
                vm.cachedCatalogCounts.value.second == 2100L &&
                prefs.cachedCatalogCountsFlow.first().first == 2100L
            ) {
                break
            }
            kotlinx.coroutines.delay(50L)
        }

        assertEquals(2100L, vm.localCatalogStats.value.totalChannels)
        assertEquals(2100L to 2100L, vm.cachedCatalogCounts.value)
        assertEquals(2100L, prefs.cachedCatalogCountsFlow.first().first)

        var loadedChannels: List<Channel> = emptyList()
        val collector = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch {
            vm.channelsState.collect { st ->
                val data = (st as? UiState.Success)?.data
                if (data != null && data.size > loadedChannels.size) {
                    loadedChannels = data
                }
            }
        }
        try {
            val sliceDeadline = System.currentTimeMillis() + 10_000L
            while (System.currentTimeMillis() < sliceDeadline && loadedChannels.size <= 850) {
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(50L)
            }
        } finally {
            collector.cancel()
        }

        assertTrue("Expected expanded startup slice (> 850), got ${loadedChannels.size}", loadedChannels.size > 850)
        assertFalse(vm.isCatalogSeeding.value)
    }

    @Test
    fun `report exact starter and bundled catalog counts for audit verification`() = runTest {
        val starter = CatalogSeeder.starterAllDirectoryChannels
        val starterPlayable = starter.count { it.isLivePlayable }
        val ctx = RuntimeEnvironment.getApplication()
        val combined = BundledCatalogAssetLoader.loadFullCombinedCatalog(ctx)
        val combinedPlayable = combined.count { it.isLivePlayable }
        println(
            "AUDIT_COUNTS starterTotal=${starter.size} starterPlayable=$starterPlayable " +
                "combinedTotal=${combined.size} combinedPlayable=$combinedPlayable"
        )
        assertTrue(starter.isNotEmpty())
        assertTrue("Expected >= 9,000 combined live channels, got ${combined.size}", combined.size >= 9_000)
        assertEquals(combined.size, combinedPlayable)
        assertEquals(starter.size, starterPlayable)
    }
}
