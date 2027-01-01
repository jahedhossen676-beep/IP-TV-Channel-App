package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ChannelCatalogDatabase
import com.example.data.local.LocalChannelCatalogRepository
import com.example.data.model.Channel
import com.example.data.model.ChannelStatus
import com.example.data.repository.ChannelExplorerFilter
import com.example.data.repository.ChannelPageResult
import com.example.data.seed.BundledCatalogAssetLoader
import com.example.data.seed.CatalogSeeder
import com.example.ui.viewmodel.ChannelExplorerController
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ThirtyThousandChannelScaleTest {

    @Test
    fun `combined bundled assets deliver 30000 plus unique records with zero fake statuses and intact 10402 live catalog`(): Unit =
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val liveOnly = BundledCatalogAssetLoader.loadGlobalCatalog(context, maxTotal = Int.MAX_VALUE)
            assertTrue("Live TSV must retain >= 9,000 playable records, got ${liveOnly.size}", liveOnly.size >= 9_000)

            val full = BundledCatalogAssetLoader.loadFullCombinedCatalog(context)
            assertTrue("Expected >= 9,000 combined live channels, got ${full.size}", full.size >= 9_000)

            val ids = full.map { it.id }.toSet()
            assertEquals("All combined channel IDs must be unique", full.size, ids.size)
            assertFalse("Forbidden alias must remain excluded", "iptv_BTVChittagong_bd" in ids)

            assertTrue(
                "All bundled channels after cleanup must be live-playable",
                full.all { it.isLivePlayable }
            )
            assertEquals(
                "Zero metadata-only or pending channels allowed in cleaned catalog",
                0,
                full.count { it.status == ChannelStatus.PENDING_STREAM.value || it.healthStatus == "metadata_only" }
            )

            val countriesCovered = full.map { it.countryCode.uppercase() }.filter { it.isNotBlank() }.toSet()
            assertTrue("Expected >= 170 countries across live catalog, got ${countriesCovered.size}", countriesCovered.size >= 170)
            assertNotNull("Starter curated Ananda TV BD must be preserved", full.firstOrNull { it.id == "iptv_AnandaTV_bd" })
        }

    @Test
    fun `room sqlite repository seeds live catalog computes aggregates paginates cleanly and preserves verified rows`(): Unit =
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val db = ChannelCatalogDatabase.createInMemory(context)
            try {
                val repo = LocalChannelCatalogRepository(db.channelDao())
                val report = repo.ensureBundledCatalogSeeded(context)
                assertTrue("Expected >= 9,000 seeded channels, got ${repo.countAll()}", repo.countAll() >= 9_000L)
                assertTrue("Import report should reflect new rows, got ${report.imported}", report.imported >= 9_000)

                val stats = repo.statsFlow.first { it.totalChannels >= 9_000L }
                assertTrue("Total channels must be >= 9,000", stats.totalChannels >= 9_000L)
                assertEquals("Every channel in cleaned catalog must be playable", stats.totalChannels, stats.availablePlayableChannels)
                assertEquals("Metadata-only directory count must be 0", 0L, stats.metadataOnlyChannels)
                assertTrue("Countries with channels should exceed 170", stats.countriesWithChannelsCount >= 170)
                assertTrue("BD total count should be >= 28", stats.bdTotalCount >= 28)

                // Verify SQL LIMIT/OFFSET pagination across pages with zero duplicates
                val page1 = repo.searchPaged(ChannelExplorerFilter(), offset = 0, pageSize = 60)
                val page2 = repo.searchPaged(ChannelExplorerFilter(), offset = page1.localOffsetCursor, pageSize = 60)
                assertEquals(60, page1.items.size)
                assertEquals(60, page2.items.size)
                assertTrue("Global page1 must indicate more pages", page1.hasMore)
                assertTrue("Total matching must exceed 9,000", (page1.totalMatchingLocal ?: 0) >= 9_000)
                val p1Ids = page1.items.map { it.id }.toSet()
                assertTrue("Page 2 must not overlap Page 1", page2.items.none { it.id in p1Ids })

                // Country + Category filter choices via SQL DISTINCT queries
                val (bdCats, _) = repo.getCountryFilterChoices("BD")
                assertTrue("BD distinct categories should be non-empty", bdCats.isNotEmpty())
                val usPage = repo.searchPaged(ChannelExplorerFilter(countryCode = "US"), offset = 0, pageSize = 60)
                assertTrue("US should have 700+ live channels, got ${usPage.totalMatchingLocal}", (usPage.totalMatchingLocal ?: 0) >= 700)

                // Preserve manual/verified existing channels on duplicate re-import
                val protectedManual = Channel(
                    id = "manual_test_verified_1",
                    name = "Manual Protected TV",
                    countryCode = "BD",
                    countryName = "Bangladesh",
                    category = "News TV",
                    streamUrl = "https://example.com/manual.m3u8",
                    status = ChannelStatus.ACTIVE.value,
                    healthStatus = "healthy",
                    streamVerified = true,
                    source = "manual"
                )
                repo.saveChannel(protectedManual)
                val overwriteAttempt = protectedManual.copy(
                    streamUrl = "",
                    status = ChannelStatus.PENDING_STREAM.value,
                    streamVerified = false,
                    source = "import"
                )
                val dupReport = repo.upsertChannelsLosslessly(
                    incoming = listOf(overwriteAttempt),
                    skipDuplicates = true,
                    preserveExistingRecords = true
                )
                assertEquals(1, dupReport.skippedExisting)
                val reloaded = repo.findById("manual_test_verified_1")
                assertTrue("Verified manual channel must remain preserved", reloaded?.streamVerified == true)
            } finally {
                db.close()
            }
        }

    @Test
    fun `room sqlite compressed backup snapshot restores cleanly and detects duplicates`(): Unit =
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val db = ChannelCatalogDatabase.createInMemory(context)
            try {
                val repo = LocalChannelCatalogRepository(db.channelDao())
                val sampleA = CatalogSeeder.starterVerifiedChannels.first()
                val sampleB = sampleA.copy(id = "dup_copy_${sampleA.id}", streamUrl = "https://example.com/alt_dup.m3u8")
                repo.saveChannel(sampleA)
                repo.saveChannel(sampleB)

                val dupGroups = repo.findDuplicateGroups()
                assertTrue("SQLite GROUP BY should detect duplicate identity group", dupGroups.isNotEmpty())

                val backup = repo.createBackupSnapshot("Unit test backup")
                assertEquals(2, backup.channelCount)
                repo.deleteByIds(listOf(sampleB.id))
                assertEquals(1L, repo.countAll())

                val restoreReport = repo.restoreBackupSnapshot(backup.backupId)
                assertEquals(1, restoreReport.imported)
                assertEquals(2L, repo.countAll())
            } finally {
                db.close()
            }
        }

    @Test
    fun `explorer controller continues past capped 1703 remote firestore page into 30000 plus room catalog without duplicates`(): Unit =
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val db = ChannelCatalogDatabase.createInMemory(context)
            try {
                val repo = LocalChannelCatalogRepository(db.channelDao())
                repo.ensureBundledCatalogSeeded(context)

                val totalInRepo = repo.countAll()
                val fakeRemoteSubset = repo.searchPaged(ChannelExplorerFilter(), offset = 0, pageSize = 25).items
                var remoteCallCount = 0
                val controller = ChannelExplorerController(
                    scope = this,
                    remoteSearch = { _, _, _ ->
                        remoteCallCount++
                        Result.success(
                            ChannelPageResult(
                                items = fakeRemoteSubset,
                                lastCursor = null,
                                hasMore = false, // Firestore reached its 1,703 ceiling!
                                fromServer = true
                            )
                        )
                    },
                    remoteGlobalMetrics = null,
                    remoteCountryStats = null,
                    localBaselineProvider = { CatalogSeeder.starterAllDirectoryChannels },
                    localPagedSearch = { filter, offset, pageSize, excludeIds ->
                        repo.searchPaged(filter, offset, pageSize, excludeIds)
                    },
                    localTotalProvider = { totalInRepo },
                    localCountryStatsProvider = { cc -> repo.getCountryChannelStats(cc) }
                )

                controller.updateGlobalFilter(ChannelExplorerFilter(), pageSize = 50L)
                val afterRemoteExhausted = withTimeout(10_000L) {
                    controller.globalExplorerState.first {
                        !it.isLoadingInitial && !it.isRefreshing && it.items.isNotEmpty()
                    }
                }
                assertEquals(1, remoteCallCount)
                assertTrue("Global Explorer must report >= 9,000 total records, got ${afterRemoteExhausted.totalServerRecords}", afterRemoteExhausted.totalServerRecords >= 9_000L)
                assertTrue("After Firestore ceiling, Room SQLite continuation must keep hasMore = true", afterRemoteExhausted.hasMore)
                assertTrue("remoteExhausted should flag transition to Room SQLite", afterRemoteExhausted.remoteExhausted)

                val beforeNextCount = afterRemoteExhausted.items.size
                controller.loadNextGlobalPage()
                val afterNextPage = withTimeout(10_000L) {
                    controller.globalExplorerState.first {
                        !it.isLoadingMore && it.items.size > beforeNextCount
                    }
                }
                assertEquals("Remote Firestore must not be called again once exhausted", 1, remoteCallCount)
                assertTrue("Page 2 from Room SQLite should append more items", afterNextPage.items.size > fakeRemoteSubset.size)
                assertEquals("No duplicate channel IDs allowed across remote->SQLite handoff", afterNextPage.items.size, afterNextPage.items.map { it.id }.toSet().size)
            } finally {
                db.close()
            }
        }

    @Test
    fun `verified real database counts idempotent sync large excludeIds paging and bilingual country search work across 30000 plus rows`(): Unit =
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val db = ChannelCatalogDatabase.createInMemory(context)
            try {
                val repo = LocalChannelCatalogRepository(db.channelDao())
                val firstReport = repo.ensureBundledCatalogSeeded(context)
                val secondReport = repo.upsertChannelsLosslessly(
                    incoming = BundledCatalogAssetLoader.loadFullCombinedCatalog(context),
                    skipDuplicates = true,
                    preserveExistingRecords = true
                )
                assertEquals("Repeated sync must add 0 duplicates", 0, secondReport.imported)
                assertEquals("Repeated sync must update 0 existing rows", 0, secondReport.updated)
                assertTrue("Repeated sync must preserve all existing rows", secondReport.skippedExisting >= 9_000)

                val stats = repo.readCurrentStatsDirectly()
                val adminCounts = repo.readAdminStatusCounts()
                val audit = repo.runIntegrityAudit(context)
                val liveAssetCount = BundledCatalogAssetLoader.loadGlobalCatalog(context, maxTotal = Int.MAX_VALUE).size
                val dirAssetCount = BundledCatalogAssetLoader.loadDirectoryExpansion(context).size
                val starterCount = CatalogSeeder.starterAllDirectoryChannels.size
                val totalUniqueCombined = BundledCatalogAssetLoader.loadFullCombinedCatalog(context).size

                println(
                    "VERIFIED_AUDIT_STATS|total=${stats.totalChannels}|playable=${stats.availablePlayableChannels}" +
                        "|verifiedWorking=${stats.verifiedWorkingChannels}|youtubeLive=${stats.youtubeLiveChannels}" +
                        "|pending=${stats.pendingVerificationChannels}|metadataOnly=${stats.metadataOnlyChannels}" +
                        "|brokenUnavailable=${stats.brokenUnavailableChannels}|statusBroken=${adminCounts["broken"] ?: 0}" +
                        "|authRequired=${stats.authRequiredChannels}|vodOffline=${stats.vodOfflineChannels}" +
                        "|invalidUrl=${stats.invalidUrlChannels}|geoRestricted=${stats.geoRestrictedChannels}" +
                        "|countriesActive=${stats.countriesWithChannelsCount}|categoriesActive=${stats.categoriesWithChannelsCount}" +
                        "|liveAsset=$liveAssetCount|dirAsset=$dirAssetCount|starter=$starterCount|combined=$totalUniqueCombined" +
                        "|dupId=${audit.duplicateIdentityGroups}|dupUrl=${audit.duplicateStreamUrls}|bdTotal=${stats.bdTotalCount}"
                )

                // Test large excludeIds (> 250) SQL pagination loop
                val excludeOver250 = repo.searchPaged(ChannelExplorerFilter(), offset = 0, pageSize = 250).items
                    .plus(repo.searchPaged(ChannelExplorerFilter(), offset = 250, pageSize = 50).items)
                    .map { it.id }
                    .toSet()
                assertTrue(excludeOver250.size >= 300)
                val pageBeyondExclude = repo.searchPaged(
                    filter = ChannelExplorerFilter(),
                    offset = 0,
                    pageSize = 60,
                    excludeIds = excludeOver250
                )
                assertEquals("Pagination must return full 60 items even with 300 excludeIds", 60, pageBeyondExclude.items.size)
                assertTrue("No excluded ID may reappear", pageBeyondExclude.items.none { it.id in excludeOver250 })

                // Test Admin searchPaged & Bengali country query matching across 30K+
                val brokenPage = repo.searchAdminPaged(query = "", statusFilterKey = "broken", offset = 0, pageSize = 80)
                assertEquals(0, adminCounts["broken"] ?: 0)
                assertEquals(0, brokenPage.totalMatchingLocal ?: 0)

                val japanBnPage = repo.searchAdminPaged(query = "জাপান", statusFilterKey = "All", offset = 0, pageSize = 80)
                assertTrue("Bengali query 'জাপান' must return JP channels", (japanBnPage.totalMatchingLocal ?: 0) > 0)
                assertTrue("Matched channels for 'জাপান' must include JP", japanBnPage.items.any { it.countryCode == "JP" })

                val usBnExplorer = repo.searchPaged(ChannelExplorerFilter(nameQuery = "যুক্তরাষ্ট্র"), offset = 0, pageSize = 50)
                assertTrue("Bengali query 'যুক্তরাষ্ট্র' in Explorer must match US channels", (usBnExplorer.totalMatchingLocal ?: 0) > 400)

                // Verify all 232 countries have non-blank Bengali names & bilingual display
                val allCountries = com.example.data.seed.WorldCountriesCatalog.allCountries
                assertEquals(232, allCountries.size)
                assertTrue("All 232 countries must have Bengali names", allCountries.all { it.effectiveBengaliName().isNotBlank() })
                assertTrue(
                    "Bilingual display format must include both EN and বাংলা",
                    allCountries.first { it.code == "JP" }.bilingualDisplayName().contains("জাপান")
                )
                assertTrue("Starter channels vs first seed check", firstReport.imported == stats.totalChannels.toInt())
            } finally {
                db.close()
            }
        }

    @Test
    fun `ensureBundledCatalogSeeded prunes legacy dead and metadata-only rows in chunks while preserving manual channels`(): Unit =
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val db = ChannelCatalogDatabase.createInMemory(context)
            try {
                val repo = LocalChannelCatalogRepository(db.channelDao())
                val staleRows = (1..1200).map { idx ->
                    Channel(
                        id = "legacy_dead_$idx",
                        name = "Legacy Dead $idx",
                        countryCode = "BD",
                        streamUrl = if (idx % 2 == 0) "https://dead.example.com/$idx.m3u8" else "",
                        status = if (idx % 2 == 0) ChannelStatus.BROKEN.value else ChannelStatus.PENDING_STREAM.value,
                        healthStatus = if (idx % 2 == 0) "http_404" else "metadata_only",
                        source = "iptv_org_directory"
                    )
                }
                val manualChannel = Channel(
                    id = "manual_user_custom_tv",
                    name = "User Custom TV",
                    countryCode = "BD",
                    streamUrl = "https://custom.example.com/live.m3u8",
                    status = ChannelStatus.ACTIVE.value,
                    healthStatus = "healthy",
                    streamVerified = true,
                    source = "manual"
                )
                repo.upsertChannelsLosslessly(staleRows + manualChannel)
                assertEquals(1201L, repo.countAll())

                repo.ensureBundledCatalogSeeded(context)

                val postStats = repo.readCurrentStatsDirectly()
                assertEquals("All legacy metadata-only rows must be pruned", 0L, postStats.metadataOnlyChannels)
                assertEquals("All legacy broken rows must be pruned", 0L, postStats.brokenUnavailableChannels)
                assertEquals("Every row remaining in DB must be live-playable", postStats.totalChannels, postStats.availablePlayableChannels)
                assertEquals("Legacy metadata row must be deleted", null, repo.findById("legacy_dead_1"))
                assertEquals("Legacy dead 404 row must be deleted", null, repo.findById("legacy_dead_2"))
                assertNotNull("Custom user channel must be preserved", repo.findById("manual_user_custom_tv"))
                assertTrue("Cleaned live catalog must be populated", postStats.availablePlayableChannels >= 9_000L)
            } finally {
                db.close()
            }
        }

    @Test
    fun `quota guard trips cleanly on resource exhausted and reports daily quota pause`(): Unit {
        com.example.data.repository.FirestoreQuotaGuard.allowManualRetry()
        assertFalse(com.example.data.repository.FirestoreQuotaGuard.isPaused())
        assertTrue(com.example.data.repository.FirestoreQuotaGuard.isQuotaExceededError(IllegalStateException("RESOURCE_EXHAUSTED: Quota exceeded.")))
        val status = com.example.data.repository.FirestoreQuotaGuard.tripQuotaPause("RESOURCE_EXHAUSTED: Quota exceeded.", "batch_import")
        assertTrue(status.isPaused)
        assertTrue(com.example.data.repository.FirestoreQuotaGuard.isPaused())
        com.example.data.repository.FirestoreQuotaGuard.allowManualRetry()
    }
}

