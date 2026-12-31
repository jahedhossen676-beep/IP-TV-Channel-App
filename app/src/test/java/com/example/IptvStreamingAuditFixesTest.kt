package com.example

import androidx.media3.common.PlaybackException
import com.example.data.model.Channel
import com.example.data.model.ChannelStatus
import com.example.data.repository.ChannelExplorerFilter
import com.example.data.repository.ExplorerCatalogSpecs
import com.example.data.repository.LocalCatalogPaginator
import com.example.playback.DetailedPlaybackErrorCode
import com.example.playback.MultiSourcePlaybackManager
import com.example.playback.PlaybackErrorClassifier
import com.example.playback.PlaybackQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IptvStreamingAuditFixesTest {

    @Test
    fun `resolvePlaybackMimeType auto-sniffs extensionless redirects TVHeadend FLV and SmoothStreaming`() {
        // Explicit HLS manifests remain deterministic
        assertEquals(
            "application/x-mpegURL",
            PlaybackQuality.resolvePlaybackMimeType("https://cdn.example.com/live/master.m3u8?token=1", "HLS")
        )
        assertEquals(
            "application/x-mpegURL",
            PlaybackQuality.resolvePlaybackMimeType("https://cdn.example.com/live?format=m3u8", "HLS")
        )
        // Explicit DASH remains deterministic
        assertEquals(
            "application/dash+xml",
            PlaybackQuality.resolvePlaybackMimeType("https://cdn.example.com/manifest.mpd", "DASH")
        )
        // Extensionless redirects, TVHeadend MPEG-TS, FLV, and SmoothStreaming must return null (auto-sniff)
        assertNull(PlaybackQuality.resolvePlaybackMimeType("https://jmp2.uk/stvp-IN4000600Q", "HLS"))
        assertNull(PlaybackQuality.resolvePlaybackMimeType("http://115.42.65.142:9981/stream/channelid/750987367", "HLS"))
        assertNull(PlaybackQuality.resolvePlaybackMimeType("https://stream-cdn.example.com/live/feed.flv", "HLS"))
        assertNull(PlaybackQuality.resolvePlaybackMimeType("https://cdn.example.com/live/ch-lb.ism/manifest", "HLS"))
        assertNull(PlaybackQuality.resolvePlaybackMimeType("http://cdn.example.com/live/stream.ts", "HLS"))

        // Honest badges
        assertEquals("FLV", PlaybackQuality.describeStreamFormatBadge("https://cdn.example.com/live.flv", "HLS"))
        assertEquals("SmoothStream", PlaybackQuality.describeStreamFormatBadge("https://cdn.example.com/ch.ism/manifest", "HLS"))
        assertEquals("MPEG-TS", PlaybackQuality.describeStreamFormatBadge("http://115.42.65.142:9981/stream/channelid/123", "HLS"))
        assertEquals("AUTO", PlaybackQuality.describeStreamFormatBadge("https://jmp2.uk/stvp-US123", "HLS"))
    }

    @Test
    fun `error classifiers recognize ERROR_CODE_PARSING_MANIFEST_MALFORMED and 3003 container unsupported`() {
        assertEquals(
            DetailedPlaybackErrorCode.UNSUPPORTED_FORMAT,
            PlaybackErrorClassifier.classifyDetailedErrorCode(
                exoErrorCode = PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
                httpStatusCode = null,
                isRegionRestricted = false,
                isAuthRequired = false
            )
        )
        val containerMsg = PlaybackQuality.classifyPlaybackErrorMessage(
            errorCode = 3003,
            errorCodeName = "ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED",
            httpStatusCode = null,
            isNetworkOffline = false
        )
        assertTrue(containerMsg.contains("Unsupported Format"))

        val classified3003 = MultiSourcePlaybackManager.classifyFailure(
            httpStatusCode = null,
            errorCode = 3003,
            errorCodeName = "ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED"
        )
        assertEquals("ভিডিও চালু করা যায়নি", classified3003.userTitleBn)
        assertTrue(classified3003.shouldTryNextSource)
    }

    @Test
    fun `diagnosticStatusLabel reports honest 6 states and never marks untested stream as Working`() {
        val untested = Channel(
            id = "u1",
            name = "Untested TV",
            streamUrl = "https://cdn.example.com/live.m3u8",
            status = ChannelStatus.ACTIVE.value,
            healthStatus = "unknown",
            streamVerified = false
        )
        assertEquals("Not Tested", untested.diagnosticStatusLabel())
        assertEquals("Working", untested.diagnosticStatusLabel(runtimeStatusName = "PLAYING"))
        assertEquals("Buffering", untested.diagnosticStatusLabel(runtimeStatusName = "BUFFERING"))

        val verified = untested.copy(streamVerified = true, healthStatus = "healthy")
        assertEquals("Working", verified.diagnosticStatusLabel())

        val flvUnsupported = untested.copy(streamUrl = "https://cdn.example.com/live.flv")
        assertEquals("Unsupported Format", flvUnsupported.diagnosticStatusLabel())

        val broken404 = untested.copy(status = ChannelStatus.BROKEN.value, healthStatus = "http_404", healthError = "HTTP 404")
        assertEquals("Broken Stream", broken404.diagnosticStatusLabel())

        val unavailable403 = untested.copy(status = ChannelStatus.AUTH_REQUIRED.value, healthStatus = "http_403")
        assertEquals("Unavailable", unavailable403.diagnosticStatusLabel())
    }

    @Test
    fun `kids includes cartoon tv and international matches global broadcasters`() {
        val sample = listOf(
            Channel(id = "k1", name = "Kids Fun", category = "Kids TV", countryCode = "US", status = "active", streamUrl = "https://a.com/1.m3u8"),
            Channel(id = "k2", name = "Toon World", category = "Cartoon TV", countryCode = "IN", status = "active", streamUrl = "https://a.com/2.m3u8"),
            Channel(id = "s1", name = "Star Sports", category = "Sports TV", countryCode = "IN", status = "active", streamUrl = "https://a.com/3.m3u8"),
            Channel(id = "i1", name = "DW English", category = "International TV", countryCode = "DE", status = "active", streamUrl = "https://a.com/4.m3u8"),
            Channel(id = "i2", name = "BBC World News", category = "News TV", countryCode = "GB", status = "active", streamUrl = "https://a.com/5.m3u8"),
            Channel(id = "i3", name = "Local City News", category = "News TV", countryCode = "US", status = "active", streamUrl = "https://a.com/6.m3u8")
        )

        val kidsSpec = ExplorerCatalogSpecs.findCategorySpec("Kids")!!
        assertTrue("Cartoon TV" in kidsSpec.allNormalizedCategories)

        val kidsMatches = LocalCatalogPaginator.fetchPage(sample, ChannelExplorerFilter(category = "Kids"))
        assertEquals(listOf("k1", "k2"), kidsMatches.items.map { it.id }.sorted())

        val sportsMatches = LocalCatalogPaginator.fetchPage(sample, ChannelExplorerFilter(category = "Sports"))
        assertEquals(listOf("s1"), sportsMatches.items.map { it.id })

        val intlMatches = LocalCatalogPaginator.fetchPage(sample, ChannelExplorerFilter(category = "International"))
        assertEquals(listOf("i1", "i2"), intlMatches.items.map { it.id }.sorted())
    }

    @Test
    fun `classifyProbePayload rejects HTML JSON FLV empty and invalid manifests honestly`() {
        val htmlBom = "\uFEFF<!DOCTYPE html><html><body>Error</body></html>".toByteArray(Charsets.UTF_8)
        val htmlVerdict = com.example.data.network.GlobalChannelSyncService.classifyProbePayload(
            bytes = htmlBom,
            contentType = "text/plain",
            lowerUrl = "https://cdn.example.com/live.m3u8",
            declaredFormat = "HLS",
            isManifest = true
        )
        assertEquals(false, htmlVerdict.isHealthy)
        assertEquals("invalid_url", htmlVerdict.statusCategory)

        val jsonErr = """{"error":"geo blocked"}""".toByteArray(Charsets.UTF_8)
        val jsonVerdict = com.example.data.network.GlobalChannelSyncService.classifyProbePayload(
            bytes = jsonErr,
            contentType = "application/json",
            lowerUrl = "https://cdn.example.com/live.m3u8",
            declaredFormat = "HLS",
            isManifest = true
        )
        assertEquals(false, jsonVerdict.isHealthy)
        assertEquals("invalid_url", jsonVerdict.statusCategory)

        val flvBytes = byteArrayOf('F'.code.toByte(), 'L'.code.toByte(), 'V'.code.toByte(), 0x01, 0x05)
        val flvVerdict = com.example.data.network.GlobalChannelSyncService.classifyProbePayload(
            bytes = flvBytes,
            contentType = "video/x-flv",
            lowerUrl = "https://cdn.example.com/live.flv",
            declaredFormat = "FLV",
            isManifest = false
        )
        assertEquals(false, flvVerdict.isHealthy)
        assertEquals("unsupported_format", flvVerdict.statusCategory)
        assertEquals("FLV", flvVerdict.detectedFormat)

        val emptyVerdict = com.example.data.network.GlobalChannelSyncService.classifyProbePayload(
            bytes = ByteArray(0),
            contentType = "application/vnd.apple.mpegurl",
            lowerUrl = "https://cdn.example.com/live.m3u8",
            declaredFormat = "HLS",
            isManifest = true
        )
        assertEquals(false, emptyVerdict.isHealthy)
        assertEquals("broken", emptyVerdict.statusCategory)

        val junkManifest = "NOT A PLAYLIST".toByteArray(Charsets.UTF_8)
        val junkVerdict = com.example.data.network.GlobalChannelSyncService.classifyProbePayload(
            bytes = junkManifest,
            contentType = "application/octet-stream",
            lowerUrl = "https://cdn.example.com/live.m3u8",
            declaredFormat = "HLS",
            isManifest = true
        )
        assertEquals(false, junkVerdict.isHealthy)
        assertEquals("invalid_url", junkVerdict.statusCategory)
    }

    @Test
    fun `classifyProbePayload accepts real HLS DASH and MPEG-TS payloads and blocks SSRF hosts`() {
        val hlsVerdict = com.example.data.network.GlobalChannelSyncService.classifyProbePayload(
            bytes = "#EXTM3U\n#EXT-X-VERSION:3\n".toByteArray(Charsets.UTF_8),
            contentType = "application/vnd.apple.mpegurl",
            lowerUrl = "https://cdn.example.com/live.m3u8",
            declaredFormat = "HLS",
            isManifest = true
        )
        assertTrue(hlsVerdict.isHealthy)
        assertEquals("HLS", hlsVerdict.detectedFormat)
        assertTrue(hlsVerdict.isHlsManifest)

        val dashVerdict = com.example.data.network.GlobalChannelSyncService.classifyProbePayload(
            bytes = "<?xml version=\"1.0\"?><MPD type=\"dynamic\"></MPD>".toByteArray(Charsets.UTF_8),
            contentType = "application/dash+xml",
            lowerUrl = "https://cdn.example.com/manifest.mpd",
            declaredFormat = "DASH",
            isManifest = true
        )
        assertTrue(dashVerdict.isHealthy)
        assertEquals("DASH", dashVerdict.detectedFormat)

        val tsBytes = ByteArray(188).apply { this[0] = 0x47.toByte() }
        val tsVerdict = com.example.data.network.GlobalChannelSyncService.classifyProbePayload(
            bytes = tsBytes,
            contentType = "video/mp2t",
            lowerUrl = "http://cdn.example.com:9981/stream/channelid/123",
            declaredFormat = "MPEG-TS",
            isManifest = false
        )
        assertTrue(tsVerdict.isHealthy)
        assertEquals("MPEG-TS", tsVerdict.detectedFormat)

        assertEquals(false, com.example.data.network.BulkCatalogParser.isSafeHttpUrl("http://127.0.0.1:8080/live.m3u8"))
        assertEquals(false, com.example.data.network.BulkCatalogParser.isSafeHttpUrl("http://localhost/live.m3u8"))
        assertEquals(false, com.example.data.network.BulkCatalogParser.isSafeHttpUrl("http://192.168.1.1/live.m3u8"))
        assertTrue(com.example.data.network.BulkCatalogParser.isSafeHttpUrl("https://cdn.example.com/live.m3u8"))
    }
}
