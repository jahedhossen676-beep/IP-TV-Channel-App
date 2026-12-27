package com.example

import com.example.data.network.IptvOrgLiveApi
import com.example.data.seed.BundledCatalogAssetLoader
import com.example.playback.DeveloperDiagnosticsState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class DeveloperDiagnosticsTest {

    @Before
    fun setUp() {
        DeveloperDiagnosticsState.clearForTesting()
    }

    @After
    fun tearDown() {
        DeveloperDiagnosticsState.clearForTesting()
    }

    @Test
    fun redactSensitiveUrl_stripsQueryUserinfoAndXtreamCredentials() {
        val tmdbUrl = "https://api.themoviedb.org/3/movie/popular?api_key=SECRET12345&page=1"
        val redactedTmdb = DeveloperDiagnosticsState.redactSensitiveUrl(tmdbUrl)
        assertFalse(redactedTmdb.contains("SECRET12345"))
        assertEquals("https://api.themoviedb.org/3/movie/popular?***", redactedTmdb)

        val xtreamUrl = "https://provider.example.com:8080/live/alice_user/super_pass/12345.m3u8?token=abc999"
        val redactedXtream = DeveloperDiagnosticsState.redactSensitiveUrl(xtreamUrl)
        assertFalse(redactedXtream.contains("alice_user"))
        assertFalse(redactedXtream.contains("super_pass"))
        assertFalse(redactedXtream.contains("abc999"))
        assertEquals("https://provider.example.com/live/***/***/12345.m3u8?***", redactedXtream)

        val userInfoUrl = "https://myuser:mypass@cdn.example.net/stream/index.m3u8"
        val redactedUserInfo = DeveloperDiagnosticsState.redactSensitiveUrl(userInfoUrl)
        assertFalse(redactedUserInfo.contains("myuser"))
        assertFalse(redactedUserInfo.contains("mypass"))
        assertEquals("https://cdn.example.net/stream/index.m3u8", redactedUserInfo)
    }

    @Test
    fun redactErrorMessage_scrubsBearerTokensAndApiKeys() {
        val raw = "Failed GET api_key=XYZ999 Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.abc password=hunter2"
        val cleaned = DeveloperDiagnosticsState.redactErrorMessage(raw)
        assertFalse(cleaned.contains("XYZ999"))
        assertFalse(cleaned.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertFalse(cleaned.contains("hunter2"))
        assertTrue(cleaned.contains("api_key=***"))
        assertTrue(cleaned.contains("Bearer ***"))
        assertTrue(cleaned.contains("password=***"))
    }

    @Test
    fun snapshotAndReport_storeCountsMirrorAndRedactedFailedRequest() {
        DeveloperDiagnosticsState.updateCatalogCounts(
            bundledCount = 10_402,
            uniqueCount = 10_402,
            playableCount = 10_402
        )
        DeveloperDiagnosticsState.updateIptvApiStatus(
            lastRefreshMs = 1_700_000_000_000L,
            cachedStreamCount = 18_735,
            fromCache = false
        )
        DeveloperDiagnosticsState.updateTmdbStatus(
            configured = true,
            status = "Reachable (HTTP 200)"
        )
        DeveloperDiagnosticsState.updateNetworkStatus("Wi-Fi (Validated)")
        DeveloperDiagnosticsState.updatePlayerTelemetry(
            playerState = "PLAYING",
            activeChannelName = "NASA TV",
            activeStreamUrl = "https://ntv1.akamaized.net/hls/live/2014075/NASA-NTV1-HLS/master.m3u8?auth=TOPSECRET",
            activeMirrorNumber = 2,
            totalMirrorsForChannel = 4,
            playbackError = null
        )
        DeveloperDiagnosticsState.recordFailedRequest(
            url = "https://api.themoviedb.org/3/discover/movie?api_key=DO_NOT_SHOW&page=2",
            httpStatusCode = 429
        )

        val snap = DeveloperDiagnosticsState.snapshot.value
        assertEquals(10_402, snap.bundledChannelCount)
        assertEquals(10_402, snap.uniqueChannelCount)
        assertEquals(18_735, snap.cachedStreamCount)
        assertEquals("2 / 4", snap.formatMirrorLabel())
        assertEquals(429, snap.lastHttpStatusCode)
        assertFalse(snap.activeStreamSource.contains("TOPSECRET"))
        assertFalse(snap.lastFailedRequest.contains("DO_NOT_SHOW"))

        val report = snap.toRedactedReport()
        assertTrue(report.contains("Bundled channel records: 10402"))
        assertTrue(report.contains("Active mirror: 2 / 4"))
        assertTrue(report.contains("HTTP 429"))
        assertTrue(report.contains("key hidden"))
        assertFalse(report.contains("TOPSECRET"))
        assertFalse(report.contains("DO_NOT_SHOW"))
    }

    @Test
    fun mirrorFailoverCap_stopsEndlessLoop() {
        assertTrue(DeveloperDiagnosticsState.canAutoSwitchMirror(0))
        assertTrue(DeveloperDiagnosticsState.canAutoSwitchMirror(DeveloperDiagnosticsState.MAX_AUTO_MIRROR_SWITCHES - 1))
        assertFalse(DeveloperDiagnosticsState.canAutoSwitchMirror(DeveloperDiagnosticsState.MAX_AUTO_MIRROR_SWITCHES))
        assertFalse(DeveloperDiagnosticsState.canAutoSwitchMirror(99))
    }

    @Test
    fun hiddenDevUnlock_triggersExactlyOnSeventhTapAndResets() {
        var taps = 0
        repeat(6) {
            val (next, unlocked) = DeveloperDiagnosticsState.advanceDevUnlockTaps(taps)
            assertFalse(unlocked)
            taps = next
        }
        val (reset, unlocked) = DeveloperDiagnosticsState.advanceDevUnlockTaps(taps)
        assertTrue(unlocked)
        assertEquals(0, reset)
    }

    @Test
    fun iptvOrgLiveApi_clearForTesting_resetsRefreshMetadata() {
        IptvOrgLiveApi.clearForTesting()
        assertEquals(0L, IptvOrgLiveApi.lastLoadedAtMs)
        assertFalse(IptvOrgLiveApi.lastLoadedFromCache)
        assertEquals(0, IptvOrgLiveApi.loadedStreamCount)
        assertNull(DeveloperDiagnosticsState.snapshot.value.lastHttpStatusCode)
    }

    @Test
    fun bundledCatalogAsset_hasOver10400UniqueValidEntries() {
        val asset = File("src/main/assets/${BundledCatalogAssetLoader.ASSET_FILE_NAME}").takeIf { it.exists() }
            ?: File("app/src/main/assets/${BundledCatalogAssetLoader.ASSET_FILE_NAME}")
        assertTrue("Bundled catalog asset missing at ${asset.absolutePath}", asset.exists())

        val parsed = asset.inputStream().use { BundledCatalogAssetLoader.parseGzipTsv(it) }
        assertTrue("Expected >= 10,400 bundled channels, got ${parsed.size}", parsed.size >= 10_400)
        assertEquals("Duplicate IDs found in bundled asset", parsed.size, parsed.map { it.id }.toSet().size)
        assertTrue("Blank channel names found", parsed.none { it.name.isBlank() })
        assertTrue("Blank categories found", parsed.none { it.category.isBlank() })
        assertTrue(
            "Invalid stream URLs found",
            parsed.all { it.streamUrl.startsWith("http://") || it.streamUrl.startsWith("https://") }
        )
    }
}
