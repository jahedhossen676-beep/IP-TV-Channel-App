package com.example

import com.example.data.model.Channel
import com.example.data.network.IptvOrgLiveApi
import com.example.playback.AuthorizedStreamConfig
import com.example.playback.OfficialBroadcasterIntegration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream

@RunWith(RobolectricTestRunner::class)
class IptvOrgLiveApiTest {

    @Before
    fun setUp() {
        IptvOrgLiveApi.clearForTesting()
        OfficialBroadcasterIntegration.syncRuntimeRegistry(emptyMap())
    }

    @After
    fun tearDown() {
        IptvOrgLiveApi.clearForTesting()
        OfficialBroadcasterIntegration.syncRuntimeRegistry(emptyMap())
    }

    @Test
    fun `parseStreamsJson extracts quality, referrer, user_agent, filters unsafe urls, and ranks mirrors`() {
        val sampleJson = """
            [
              {
                "channel": "DemoTV.bd",
                "title": "Demo TV",
                "url": "http://cdn-low.example.com/live/low.m3u8",
                "quality": "480p",
                "labels": ["Geo-blocked"]
              },
              {
                "channel": "DemoTV.bd",
                "title": "Demo TV",
                "url": "https://cdn-hd.example.com/live/hd.m3u8",
                "quality": "1080p",
                "referrer": "https://demotv.example.com/live",
                "user_agent": "DemoPlayer/1.0",
                "labels": []
              },
              {
                "channel": "DemoTV.bd",
                "title": "Demo TV",
                "url": "https://cdn-mid.example.com/live/mid.m3u8",
                "quality": "720p",
                "http_referrer": "https://backup.example.com/",
                "labels": []
              },
              {
                "channel": "DemoTV.bd",
                "title": "Unsafe Local",
                "url": "http://127.0.0.1:8080/secret.m3u8",
                "quality": "1080p"
              },
              {
                "channel": "DemoTV.bd",
                "title": "Unsafe JS",
                "url": "javascript:alert(1)"
              },
              {
                "channel": null,
                "title": "Title Match News (HD)",
                "url": "https://news.example.com/stream/master.m3u8",
                "quality": "720p",
                "referrer": "https://news.example.com/watch",
                "user_agent": "NewsAgent/2.0"
              }
            ]
        """.trimIndent()

        val entries = IptvOrgLiveApi.parseStreamsJson(ByteArrayInputStream(sampleJson.toByteArray(Charsets.UTF_8)))
        assertEquals(4, entries.size)
        assertFalse(entries.any { it.url.contains("127.0.0.1") })
        assertFalse(entries.any { it.url.startsWith("javascript:") })

        val index = IptvOrgLiveApi.buildIndex(entries)
        IptvOrgLiveApi.setSnapshotForTesting(index)

        val ch = Channel(
            id = "iptv_DemoTV_bd",
            name = "Demo TV",
            streamUrl = "https://old-dead.example.com/live.m3u8"
        )
        val mirrors = IptvOrgLiveApi.resolveMirrorsForChannel(ch)
        assertEquals(3, mirrors.size)
        assertEquals("https://cdn-hd.example.com/live/hd.m3u8", mirrors[0].url)
        assertEquals("https://cdn-mid.example.com/live/mid.m3u8", mirrors[1].url)
        assertEquals("http://cdn-low.example.com/live/low.m3u8", mirrors[2].url)

        val nextAfterHd = IptvOrgLiveApi.findNextMirrors(ch, setOf("https://cdn-hd.example.com/live/hd.m3u8"))
        assertEquals(2, nextAfterHd.size)
        assertEquals("https://cdn-mid.example.com/live/mid.m3u8", nextAfterHd[0].url)

        // Title fallback when channel field is null
        val titleCh = Channel(id = "custom_123", name = "Title Match News")
        val titleMirrors = IptvOrgLiveApi.resolveMirrorsForChannel(titleCh)
        assertEquals(1, titleMirrors.size)
        assertEquals("https://news.example.com/stream/master.m3u8", titleMirrors[0].url)
    }

    @Test
    fun `OfficialBroadcasterIntegration forwards iptv-org Referer and User-Agent headers for manifest and ts segments`() {
        IptvOrgLiveApi.registerInlineHeaders(
            url = "https://stream.example.com/hls/ch1/index.m3u8",
            referrer = "https://broadcaster.example.com/live",
            userAgent = "BroadcasterApp/3.0"
        )

        val manifestHeaders = OfficialBroadcasterIntegration.headersForStreamUri("https://stream.example.com/hls/ch1/index.m3u8")
        assertEquals("https://broadcaster.example.com/live", manifestHeaders["Referer"])
        assertEquals("BroadcasterApp/3.0", manifestHeaders["User-Agent"])

        val segmentHeaders = OfficialBroadcasterIntegration.headersForStreamUri("https://stream.example.com/hls/ch1/seg001.ts")
        assertEquals("https://broadcaster.example.com/live", segmentHeaders["Referer"])
        assertEquals("BroadcasterApp/3.0", segmentHeaders["User-Agent"])

        // Security: never transmit Authorization over cleartext HTTP even on manual override
        OfficialBroadcasterIntegration.registerRuntimeOverride(
            AuthorizedStreamConfig(
                channelId = "ch_http",
                streamUrl = "http://plain.example.com/live/index.m3u8",
                bearerToken = "secret_token",
                referer = "https://broadcaster.example.com/"
            )
        )
        val httpHeaders = OfficialBroadcasterIntegration.headersForStreamUri("http://plain.example.com/live/index.m3u8")
        assertFalse(httpHeaders.containsKey("Authorization"))
        assertEquals("https://broadcaster.example.com/", httpHeaders["Referer"])
        assertTrue(httpHeaders.isNotEmpty())
    }
}
