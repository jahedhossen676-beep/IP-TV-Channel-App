package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ChannelCatalogDatabase
import com.example.data.local.LocalChannelCatalogRepository
import com.example.data.repository.ChannelExplorerFilter
import com.example.data.seed.BundledCatalogAssetLoader
import com.example.security.AppLockManager
import com.example.ui.screens.player.PlayerZoomHelper
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FullAuditReconciliationTest {

    private lateinit var ctx: Context
    private lateinit var db: ChannelCatalogDatabase
    private lateinit var repo: LocalChannelCatalogRepository

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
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
    fun reconcileTsvVsRoomUrls_playablePool_categories_andSearchLatency() = runTest {
        val liveTsv = BundledCatalogAssetLoader.loadGlobalCatalog(ctx, Int.MAX_VALUE)
        val expTsv = BundledCatalogAssetLoader.loadDirectoryExpansion(ctx)
        val tsvUrlIds = (liveTsv + expTsv)
            .filter { it.streamUrl.isNotBlank() }
            .map { it.id }
            .toSet()

        val full = BundledCatalogAssetLoader.loadFullCombinedCatalog(ctx)
        repo.upsertChannelsLosslessly(full)

        val sqlDb = db.openHelper.readableDatabase
        val roomTotal = sqlDb.query("SELECT COUNT(*) FROM channels").use { if (it.moveToFirst()) it.getLong(0) else 0L }
        val roomWithUrl = sqlDb.query("SELECT COUNT(*) FROM channels WHERE TRIM(streamUrl) != ''").use { if (it.moveToFirst()) it.getLong(0) else 0L }
        val roomPlayable = sqlDb.query("SELECT COUNT(*) FROM channels WHERE isLivePlayableCol = 1").use { if (it.moveToFirst()) it.getLong(0) else 0L }
        val roomUrlRows = mutableListOf<Triple<String, String, String>>()
        sqlDb.query("SELECT id, name, source FROM channels WHERE TRIM(streamUrl) != ''").use { c ->
            while (c.moveToNext()) {
                roomUrlRows.add(Triple(c.getString(0), c.getString(1), c.getString(2)))
            }
        }
        val extraVsTsv = roomUrlRows.filter { it.first !in tsvUrlIds }
        val tsvMissingInRoom = tsvUrlIds - roomUrlRows.map { it.first }.toSet()

        // Breakdown of URL-bearing rows that are NOT in isLivePlayableCol = 1
        val nonPlayableBreakdown = mutableListOf<String>()
        sqlDb.query(
            "SELECT advancedStatusLabel, status, healthStatus, COUNT(*) FROM channels " +
                "WHERE TRIM(streamUrl) != '' AND isLivePlayableCol = 0 " +
                "GROUP BY advancedStatusLabel, status, healthStatus ORDER BY COUNT(*) DESC"
        ).use { c ->
            while (c.moveToNext()) {
                nonPlayableBreakdown.add("${c.getString(0)}/${c.getString(1)}/${c.getString(2)}=${c.getInt(3)}")
            }
        }

        // Breakdown of blank-URL rows that are NOT labelled METADATA ONLY
        val blankUrlNonMeta = mutableListOf<String>()
        sqlDb.query(
            "SELECT advancedStatusLabel, status, COUNT(*) FROM channels " +
                "WHERE TRIM(streamUrl) = '' AND advancedStatusLabel != 'METADATA ONLY' " +
                "GROUP BY advancedStatusLabel, status ORDER BY COUNT(*) DESC"
        ).use { c ->
            while (c.moveToNext()) {
                blankUrlNonMeta.add("${c.getString(0)}/${c.getString(1)}=${c.getInt(2)}")
            }
        }

        val intlCount = repo.countMatching(ChannelExplorerFilter(category = "International TV"))
        val t0 = System.nanoTime()
        val enRes = repo.searchPaged(ChannelExplorerFilter(nameQuery = "Bangladesh"), offset = 0, pageSize = 50)
        val t1 = System.nanoTime()
        val bnRes = repo.searchPaged(ChannelExplorerFilter(nameQuery = "বাংলাদেশ"), offset = 0, pageSize = 50)
        val t2 = System.nanoTime()
        val sportsRes = repo.searchPaged(ChannelExplorerFilter(category = "Sports TV"), offset = 0, pageSize = 50)
        val t3 = System.nanoTime()

        val dupIdGroups = db.channelDao().countDuplicateIdentityGroups()
        val dupUrls = db.channelDao().countDuplicateStreamUrls()
        val stats = repo.readCurrentStatsDirectly()

        println(
            "AUDIT_RECON|total=$roomTotal|tsvLive=${liveTsv.size}|tsvExp=${expTsv.size}|tsvUrlIds=${tsvUrlIds.size}|" +
                "roomWithUrl=$roomWithUrl|extraVsTsv=${extraVsTsv.size}|tsvMissingInRoom=${tsvMissingInRoom.size}|" +
                "roomPlayable=$roomPlayable|urlMinusPlayable=${roomWithUrl - roomPlayable}|" +
                "intlTv=$intlCount|dupIdGroups=$dupIdGroups|dupUrls=$dupUrls|" +
                "metaOnly=${stats.metadataOnlyChannels}|pending=${stats.pendingVerificationChannels}|" +
                "verified=${stats.verifiedWorkingChannels}|yt=${stats.youtubeLiveChannels}|" +
                "broken=${stats.brokenUnavailableChannels}|auth=${stats.authRequiredChannels}|" +
                "geo=${stats.geoRestrictedChannels}|vod=${stats.vodOfflineChannels}|disabled=${stats.disabledChannels}"
        )
        println("AUDIT_EXTRA_URLS|" + extraVsTsv.joinToString(";") { "${it.first}(${it.second},${it.third})" })
        println("AUDIT_NON_PLAYABLE_URL_BREAKDOWN|" + nonPlayableBreakdown.joinToString(";"))
        println("AUDIT_BLANK_URL_NON_META|" + blankUrlNonMeta.joinToString(";"))
        println(
            "AUDIT_SEARCH_MS|enBd=${(t1 - t0) / 1_000_000}ms(${enRes.totalMatchingLocal})|" +
                "bnBd=${(t2 - t1) / 1_000_000}ms(${bnRes.totalMatchingLocal})|" +
                "sports=${(t3 - t2) / 1_000_000}ms(${sportsRes.totalMatchingLocal})"
        )

        assertTrue("Expected >= 9,000 Room channels, got $roomTotal", roomTotal >= 9_000L)
        assertTrue("Expected >= 9,000 TSV URL IDs, got ${tsvUrlIds.size}", tsvUrlIds.size >= 9_000)
        assertEquals(roomTotal, roomWithUrl)
        assertEquals(roomTotal, roomPlayable)
        assertEquals(0L, roomWithUrl - roomPlayable)
        assertEquals(0L, stats.metadataOnlyChannels)
        assertEquals(0L, stats.brokenUnavailableChannels)
        assertEquals(0L, stats.authRequiredChannels)
        assertEquals(0, dupIdGroups)
        assertEquals(0, dupUrls)
        assertEquals(enRes.totalMatchingLocal, bnRes.totalMatchingLocal)
        assertTrue(stats.verifiedWorkingChannels + stats.youtubeLiveChannels + stats.pendingVerificationChannels +
            stats.metadataOnlyChannels + stats.brokenUnavailableChannels + stats.authRequiredChannels +
            stats.geoRestrictedChannels + stats.vodOfflineChannels + stats.disabledChannels == roomTotal)
    }

    @Test
    fun appLock_usesStrongPbkdf2_andVerifiesLegacySha256BackwardCompatibly() {
        val pinHash = AppLockManager.hashPin("482910")
        assertTrue("Expected PBKDF2 format, got: $pinHash", AppLockManager.isStrongKdfHash(pinHash))
        assertTrue(pinHash.startsWith("pbkdf2_sha256:${AppLockManager.PBKDF2_ITERATIONS}:") ||
            pinHash.startsWith("pbkdf2_sha1:${AppLockManager.PBKDF2_ITERATIONS}:"))
        assertFalse(pinHash.contains("482910"))
        assertTrue(AppLockManager.verifyPin("482910", pinHash))
        assertFalse(AppLockManager.verifyPin("482911", pinHash))

        val patHash = AppLockManager.hashPattern(listOf(0, 1, 4, 7, 8))
        assertTrue(AppLockManager.isStrongKdfHash(patHash))
        assertTrue(AppLockManager.verifyPattern(listOf(0, 1, 4, 7, 8), patHash))
        assertFalse(AppLockManager.verifyPattern(listOf(0, 1, 4, 7), patHash))

        // Verify backward compatibility with legacy 2-part salted SHA-256 hash
        val salt = ByteArray(16) { it.toByte() }
        val md = MessageDigest.getInstance("SHA-256")
        md.update(salt)
        md.update("1357".toByteArray(Charsets.UTF_8))
        val legacyHex = salt.joinToString("") { "%02x".format(it) } + ":" +
            md.digest().joinToString("") { "%02x".format(it) }
        assertFalse(AppLockManager.isStrongKdfHash(legacyHex))
        assertTrue(AppLockManager.verifyPin("1357", legacyHex))
        assertFalse(AppLockManager.verifyPin("9999", legacyHex))
    }

    @Test
    fun zoomHelper_rotationReclamp_keepsPanWithinNewPortraitBounds() {
        // Landscape 2400x1080 zoomed to 2.5x -> maxX = 1800, maxY = 810
        val (lx, ly) = PlayerZoomHelper.clampOffset(1600f, 700f, 2.5f, 2400f, 1080f)
        assertEquals(1600f, lx, 0.01f)
        assertEquals(700f, ly, 0.01f)
        // Rotate to Portrait 1080x607 at 2.5x -> maxX = 810, maxY = 455.25
        val (px, py) = PlayerZoomHelper.clampOffset(lx, ly, 2.5f, 1080f, 607f)
        assertEquals(810f, px, 0.01f)
        assertEquals(455.25f, py, 0.01f)
    }
}
