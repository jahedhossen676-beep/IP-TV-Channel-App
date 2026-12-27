package com.example

import com.example.data.seed.BundledGlobalCatalog
import com.example.playback.MultiSourcePlaybackManager
import com.example.playback.OfficialBroadcasterIntegration
import com.example.playback.PlaybackSourceKind
import com.example.playback.YouTubeLiveResolution
import com.example.playback.YouTubeLiveResolver
import com.example.ui.screens.player.YouTubePlaybackMode
import com.example.ui.screens.player.classifyYouTubeErrorInfo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeLiveIntegrationTest {

    @Test
    fun `news 24 has verified live video ID and is marked as youtube embed`() {
        val news24 = BundledGlobalCatalog.bangladeshLiveChannels.first { it.id == "iptv_News24_bd" }
        assertEquals("News 24", news24.name)
        assertTrue(news24.isYouTubeEmbed)
        assertEquals("DHe9z36hUPc", news24.youtubeVideoId)
        assertEquals("UCb2O5Uo4a26CdTE7_2QA-jA", news24.youtubeChannelId)
    }

    @Test
    fun `youtube live resolver preseeds known working live video IDs`() {
        assertEquals("DHe9z36hUPc", YouTubeLiveResolver.getKnownLiveVideoId("iptv_News24_bd"))
        assertEquals("oMEN4rhz-Zc", YouTubeLiveResolver.getKnownLiveVideoId("iptv_JamunaTV_bd"))
        assertEquals("Gd66yq0Qy8Q", YouTubeLiveResolver.getKnownLiveVideoId("iptv_SomoyNewsTV_bd"))
        assertEquals("VugdU1G5OiA", YouTubeLiveResolver.getKnownLiveVideoId("iptv_DBCNews_bd"))
    }

    @Test
    fun `youtube playback mode badges accurately match all user requirements`() {
        assertEquals("LIVE NOW", YouTubePlaybackMode.LIVE_NOW.badgeLabel)
        assertEquals("LOADING", YouTubePlaybackMode.LOADING.badgeLabel)
        assertEquals("PLAYING", YouTubePlaybackMode.PLAYING.badgeLabel)
        assertEquals("BUFFERING", YouTubePlaybackMode.BUFFERING.badgeLabel)
        assertEquals("YOUTUBE ONLY", YouTubePlaybackMode.EXTERNAL_YOUTUBE_ONLY.badgeLabel)
        assertEquals("EMBED NOT ALLOWED", YouTubePlaybackMode.EMBED_NOT_ALLOWED.badgeLabel)
        assertEquals("LIVE ENDED", YouTubePlaybackMode.LIVE_ENDED.badgeLabel)
        assertEquals("TEMPORARILY UNAVAILABLE", YouTubePlaybackMode.TEMPORARILY_UNAVAILABLE.badgeLabel)
    }

    @Test
    fun `embed restrictions 101 and 150 produce clean Bengali copy and external-only guidance`() {
        val err101 = classifyYouTubeErrorInfo(101)
        assertTrue(err101.isEmbedRestricted)
        assertTrue(err101.externalOnly)
        assertFalse(err101.isRetryable)
        assertFalse(err101.canFallbackToChannelLive)
        assertTrue(err101.userTitleBn.contains("অফিসিয়াল YouTube"))
        assertTrue(err101.userMessageBn.contains("YouTube"))

        val err150 = classifyYouTubeErrorInfo(150)
        assertTrue(err150.isEmbedRestricted)
        assertTrue(err150.externalOnly)
        assertFalse(err150.isRetryable)
    }

    @Test
    fun `designated broadcaster check separates BTV and Sangsad from general web channels`() {
        assertTrue(OfficialBroadcasterIntegration.isDesignatedBroadcaster("iptv_BTVNational_bd"))
        assertTrue(OfficialBroadcasterIntegration.isDesignatedBroadcaster("iptv_SangsadTV_bd"))
        assertTrue(OfficialBroadcasterIntegration.isDesignatedBroadcaster("iptv_TSports_bd"))

        // News 24 and Jamuna TV are general channels, not tokenized broadcaster portals
        assertFalse(OfficialBroadcasterIntegration.isDesignatedBroadcaster("iptv_News24_bd"))
        assertFalse(OfficialBroadcasterIntegration.isDesignatedBroadcaster("iptv_JamunaTV_bd"))
    }

    @Test
    fun `source chain incorporates official youtube embed candidate`() {
        val news24 = BundledGlobalCatalog.bangladeshLiveChannels.first { it.id == "iptv_News24_bd" }
        val chain = MultiSourcePlaybackManager.buildSourceChain(news24)

        val ytCandidate = MultiSourcePlaybackManager.findYouTubeCandidate(chain)
        assertNotNull(ytCandidate)
        assertEquals(PlaybackSourceKind.OFFICIAL_YOUTUBE_EMBED, ytCandidate?.kind)
        assertTrue(ytCandidate?.url?.contains("DHe9z36hUPc") == true)
    }
}
