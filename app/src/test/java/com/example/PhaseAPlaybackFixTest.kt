package com.example

import com.example.data.model.Channel
import com.example.data.network.IptvOrgLiveApi
import com.example.data.network.IptvOrgStreamEntry
import com.example.playback.AuthorizedStreamConfig
import com.example.playback.MultiSourcePlaybackManager
import com.example.playback.OfficialBroadcasterIntegration
import com.example.playback.StreamingHttpPool
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhaseAPlaybackFixTest {

    @After
    fun tearDown() {
        IptvOrgLiveApi.clearForTesting()
        OfficialBroadcasterIntegration.syncRuntimeRegistry(emptyMap())
    }

    @Test
    fun streamPrefixMatch_ignoresSlashesInsideQueryString() {
        val registered = "https://cdn.example.com/live/ch1/master.m3u8?redirect=https://other.host/path"
        val childSegment = "https://cdn.example.com/live/ch1/seg_001.ts?token=abc"
        val differentHost = "https://evil.example.com/live/ch1/seg_001.ts"
        val differentDir = "https://cdn.example.com/live/ch2/seg_001.ts"

        assertTrue(IptvOrgLiveApi.isSameStreamPrefix(registered, childSegment))
        assertFalse(IptvOrgLiveApi.isSameStreamPrefix(registered, differentHost))
        assertFalse(IptvOrgLiveApi.isSameStreamPrefix(registered, differentDir))
    }

    @Test
    fun resolveMirrors_preventsCrossCountryTitleCollision() {
        val usEntry = IptvOrgStreamEntry(
            channelId = "News24.us",
            title = "News 24",
            url = "https://us.example.com/news24/index.m3u8"
        )
        val bdEntry = IptvOrgStreamEntry(
            channelId = "News24Alt.bd",
            title = "News 24",
            url = "https://bd.example.com/news24/index.m3u8"
        )
        IptvOrgLiveApi.setSnapshotForTesting(IptvOrgLiveApi.buildIndex(listOf(usEntry, bdEntry)))

        val bdChannel = Channel(
            id = "custom_news24_bd",
            name = "News 24",
            countryCode = "BD",
            countryName = "Bangladesh",
            category = "News TV",
            streamUrl = "https://primary.bd.example.com/live.m3u8"
        )
        val matched = IptvOrgLiveApi.resolveMirrorsForChannel(bdChannel)

        assertEquals(1, matched.size)
        assertEquals("https://bd.example.com/news24/index.m3u8", matched.first().url)
    }

    @Test
    fun headersForUri_sanitizesControlCharsAndPropagatesToChildSegments() {
        val url = "https://stream.example.in/live/mtv/playlist.m3u8?sig=a/b"
        IptvOrgLiveApi.registerInlineHeaders(
            url = url,
            referrer = "https://bhoomtv.org/\r\n",
            userAgent = "Mozilla/5.0\r\nX-Injected: bad"
        )

        val headers = IptvOrgLiveApi.headersForUri("https://stream.example.in/live/mtv/chunk_1.ts")
        assertEquals("https://bhoomtv.org/", headers["Referer"])
        assertFalse(headers["User-Agent"].orEmpty().contains('\r'))
        assertFalse(headers["User-Agent"].orEmpty().contains('\n'))
    }

    @Test
    fun officialHeaders_stripAuthorizationOnCleartextHttp() {
        val httpUrl = "http://legacy.example.pk/live/ch/playlist.m3u8"
        OfficialBroadcasterIntegration.syncRuntimeRegistry(
            mapOf(
                "test_pk" to AuthorizedStreamConfig(
                    channelId = "test_pk",
                    streamUrl = httpUrl,
                    bearerToken = "secret-token",
                    referer = "https://live.example.pk/"
                )
            )
        )

        val headers = OfficialBroadcasterIntegration.headersForStreamUri("http://legacy.example.pk/live/ch/seg0.ts")
        assertFalse(headers.containsKey("Authorization"))
        assertEquals("https://live.example.pk/", headers["Referer"])
    }

    @Test
    fun classifyFailure_marksGeoRestrictedAnd451AsNonPermanent() {
        val geo = MultiSourcePlaybackManager.classifyFailure(
            httpStatusCode = 451,
            errorCode = 2004,
            errorCodeName = "ERROR_CODE_IO_BAD_HTTP_STATUS",
            isGeoRestricted = true
        )
        assertFalse(geo.isPermanent)
        assertTrue(geo.shouldTryNextSource)

        val rateLimit = MultiSourcePlaybackManager.classifyFailure(
            httpStatusCode = 429,
            errorCode = 2004,
            errorCodeName = "ERROR_CODE_IO_BAD_HTTP_STATUS"
        )
        assertFalse(rateLimit.isPermanent)

        val server503 = MultiSourcePlaybackManager.classifyFailure(
            httpStatusCode = 503,
            errorCode = 2004,
            errorCodeName = "ERROR_CODE_IO_BAD_HTTP_STATUS"
        )
        assertFalse(server503.isPermanent)
    }

    @Test
    fun streamingHttpPool_hasBoundedErrorBodyAndFailFastTimeouts() {
        assertEquals(4_096, StreamingHttpPool.MAX_ERROR_BODY_BYTES)
        assertEquals(5_500L, StreamingHttpPool.CONNECT_TIMEOUT_MS)
        assertEquals(8_000L, StreamingHttpPool.READ_TIMEOUT_MS)
    }
}
