package com.example

import com.example.data.model.Channel
import com.example.data.seed.BundledGlobalCatalog
import com.example.data.seed.CatalogSeeder
import com.example.playback.BangladeshStreamDiagnostics
import com.example.playback.BdDiagnosticStatus
import com.example.playback.LivePlaybackStatus
import com.example.playback.MultiSourcePlaybackManager
import com.example.playback.OfficialBroadcasterIntegration
import com.example.playback.PlaybackSourceKind
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException

class BangladeshRestorationTest {

    @After
    fun tearDown() {
        BangladeshStreamDiagnostics.clearCache()
    }

    @Test
    fun `official BTV broadcasters point to verified direct channel pages and honest notes`() {
        assertEquals(
            "https://www.btvlive.gov.bd/channel/BTV",
            OfficialBroadcasterIntegration.officialBroadcasters["iptv_BTVNational_bd"]?.portalUrl
        )
        assertEquals(
            "https://www.btvlive.gov.bd/channel/BTV-News",
            OfficialBroadcasterIntegration.officialBroadcasters["iptv_BTVNews_bd"]?.portalUrl
        )
        assertEquals(
            "https://www.btvlive.gov.bd/channel/BTV-Chattogram",
            OfficialBroadcasterIntegration.officialBroadcasters["iptv_BTVChattogram_bd"]?.portalUrl
        )
        assertEquals(
            "https://www.btvlive.gov.bd/channel/Sangsad-Television",
            OfficialBroadcasterIntegration.officialBroadcasters["iptv_SangsadTV_bd"]?.portalUrl
        )
        val btvWorld = OfficialBroadcasterIntegration.officialBroadcasters["iptv_BTVWorld_bd"]
        assertEquals("https://www.btvlive.gov.bd/", btvWorld?.portalUrl)
        assertTrue(btvWorld?.integrationNoteBn.orEmpty().contains("BTV World"))

        // BTV News logo must be direct CloudFront JPEG, not /_next/image proxy
        val btvNewsCatalog = BundledGlobalCatalog.bangladeshPendingDirectory.first { it.id == "iptv_BTVNews_bd" }
        assertFalse(btvNewsCatalog.logoUrl.contains("/_next/image"))
        assertTrue(btvNewsCatalog.logoUrl.startsWith("https://d38ll44lbmt52p.cloudfront.net/"))
    }

    @Test
    fun `Rajdhani TV exposes deep-segment verified Tier 5 backup HLS candidate`() {
        val rajdhani = BundledGlobalCatalog.bangladeshLiveChannels.first { it.id == "iptv_RajdhaniTV_bd" }
        val chain = MultiSourcePlaybackManager.buildSourceChain(
            channel = rajdhani,
            officialSpec = OfficialBroadcasterIntegration.findSpec(rajdhani)
        )
        val backup = MultiSourcePlaybackManager.findBackupCandidate(chain)
        assertNotNull(backup)
        assertEquals(PlaybackSourceKind.AUTHORIZED_BACKUP_SOURCE, backup?.kind)
        assertEquals("https://stream.shariarsuvo.com/hls6/rajdhanicable.m3u8", backup?.url)
        assertTrue(chain.last().kind == PlaybackSourceKind.AUTHORIZED_BACKUP_SOURCE)
    }

    @Test
    fun `deep probe catches CloudFront segment 403, HTML login gates, 404, timeout, and never fakes Working Live`() {
        val dummy = Channel(
            id = "iptv_BTVNational_bd",
            name = "BTV National",
            countryCode = "BD",
            streamUrl = "https://streams.btvlive.gov.bd/live/test/index.m3u8"
        )

        // 1. Manifest 200 #EXTM3U + segment 403 CloudFront XML => HTTP 403
        val cf403 = BangladeshStreamDiagnostics.classifyDeepProbe(
            channel = dummy,
            manifestHttpCode = 200,
            manifestContentType = "application/vnd.apple.mpegurl",
            manifestBodySample = "#EXTM3U\nchunk-0001.ts\n",
            segmentHttpCode = 403,
            segmentContentType = "text/xml",
            hasOfficialPortal = true
        )
        assertEquals(BdDiagnosticStatus.HTTP_403, cf403.status)
        assertTrue(cf403.manifestOk)
        assertFalse(cf403.segmentOk)

        // 2. HTML login page masquerading as HTTP 200 => AUTHORIZATION_REQUIRED
        val htmlLogin = BangladeshStreamDiagnostics.classifyDeepProbe(
            channel = dummy,
            manifestHttpCode = 200,
            manifestContentType = "text/html; charset=utf-8",
            manifestBodySample = "<!doctype html><html><body>Please login to continue</body></html>"
        )
        assertEquals(BdDiagnosticStatus.AUTHORIZATION_REQUIRED, htmlLogin.status)

        // 3. HTTP 404 => HTTP_404
        val notFound = BangladeshStreamDiagnostics.classifyDeepProbe(
            channel = dummy,
            manifestHttpCode = 404,
            manifestContentType = "text/plain",
            manifestBodySample = "Not Found"
        )
        assertEquals(BdDiagnosticStatus.HTTP_404, notFound.status)

        // 4. Socket timeout => TEMPORARILY_UNAVAILABLE
        val timeout = BangladeshStreamDiagnostics.classifyDeepProbe(
            channel = dummy,
            manifestHttpCode = null,
            manifestContentType = "",
            manifestBodySample = "",
            failureThrowable = SocketTimeoutException("Read timed out")
        )
        assertEquals(BdDiagnosticStatus.TEMPORARILY_UNAVAILABLE, timeout.status)

        // 5. Real MPEG-TS segment (0x47 sync byte) WITHOUT runtime first-frame => UNVERIFIED (segmentOk=true), NEVER WORKING_LIVE!
        val tsBytes = ByteArray(1024).also { it[0] = 0x47.toByte() }
        val tsOk = BangladeshStreamDiagnostics.classifyDeepProbe(
            channel = dummy,
            manifestHttpCode = 200,
            manifestContentType = "application/vnd.apple.mpegurl",
            manifestBodySample = "#EXTM3U\nchunk-0001.ts\n",
            segmentHttpCode = 200,
            segmentContentType = "video/mp2t",
            segmentBytes = tsBytes
        )
        assertEquals(BdDiagnosticStatus.UNVERIFIED, tsOk.status)
        assertTrue(tsOk.segmentOk)
        assertTrue(tsOk.isMpegTs)

        // Only actual player first-frame PLAYING promotes to WORKING_LIVE
        assertEquals(
            BdDiagnosticStatus.WORKING_LIVE,
            BangladeshStreamDiagnostics.resolveDirectoryStatus(dummy, LivePlaybackStatus.PLAYING, tsOk)
        )
        assertEquals(
            BdDiagnosticStatus.UNVERIFIED,
            BangladeshStreamDiagnostics.resolveDirectoryStatus(dummy, null, tsOk)
        )
    }

    @Test
    fun `extractFirstPlaylistEntryUri resolves relative HLS segments accurately`() {
        val playlist = """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXTINF:6.0,
            chunk-stream-0001.ts?token=abc
        """.trimIndent()
        val resolved = BangladeshStreamDiagnostics.extractFirstPlaylistEntryUri(
            playlist,
            "https://streams.example.com/live/bd/index.m3u8"
        )
        assertEquals("https://streams.example.com/live/bd/chunk-stream-0001.ts?token=abc", resolved)
    }

    @Test
    fun `BD catalog has zero duplicates and mergeWithBaselineIfStale drops legacy BTVChittagong duplicate`() {
        val allBd = BundledGlobalCatalog.bangladeshLiveChannels + BundledGlobalCatalog.bangladeshPendingDirectory
        assertEquals(80, allBd.size)
        assertEquals(80, allBd.map { it.id }.distinct().size)
        assertEquals(80, allBd.map { CatalogSeeder.normalizedIdentityKey(it) }.distinct().size)

        // Simulate stale Firestore snapshot containing 81 BD channels (with legacy iptv_BTVChittagong_bd)
        val legacyDup = Channel(
            id = "iptv_BTVChittagong_bd",
            name = "BTV Chittagong",
            countryCode = "BD",
            countryName = "Bangladesh",
            status = "auth_required",
            healthStatus = "auth_required"
        )
        val remoteWithDup = CatalogSeeder.starterAllDirectoryChannels + legacyDup
        val merged = CatalogSeeder.mergeWithBaselineIfStale(remoteWithDup)
        val bdAfterMerge = merged.filter { it.countryCode.equals("BD", ignoreCase = true) }
        assertEquals(80, bdAfterMerge.size)
        assertTrue(bdAfterMerge.none { it.id == "iptv_BTVChittagong_bd" })
    }
}
