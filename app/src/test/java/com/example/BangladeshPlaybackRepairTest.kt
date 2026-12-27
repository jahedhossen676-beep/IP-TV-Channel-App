package com.example

import com.example.data.model.Channel
import com.example.data.seed.BundledGlobalCatalog
import com.example.playback.AuthorizedStreamConfig
import com.example.playback.LivePlaybackStatus
import com.example.playback.MultiSourcePlaybackManager
import com.example.playback.OfficialBroadcasterIntegration
import com.example.playback.PlaybackRuntimeState
import com.example.playback.PlaybackSourceKind
import com.example.ui.screens.player.classifyYouTubeErrorInfo
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BangladeshPlaybackRepairTest {

    @After
    fun tearDown() {
        PlaybackRuntimeState.clearChannelRuntimeStatuses()
    }

    @Test
    fun `multi-source chain strictly obeys authorized 4-tier priority order`() {
        val ch = Channel(
            id = "iptv_TestBD_bd",
            name = "Test BD TV",
            countryCode = "BD",
            streamUrl = "https://cdn.example.com/live/playlist.m3u8",
            streamFormat = "HLS",
            status = "active",
            healthStatus = "healthy",
            streamVerified = false,
            youtubeChannelId = "UCxHoBXkY88Tb8z1Ssj6CWsQ",
            youtubeVideoId = "Gd66yq0Qy8Q",
            officialWebsite = "https://example.com/"
        )
        val overrideCfg = AuthorizedStreamConfig(
            channelId = ch.id,
            streamUrl = "https://official.example.com/session/master.m3u8"
        )

        val chain = MultiSourcePlaybackManager.buildSourceChain(
            channel = ch,
            overrideConfig = overrideCfg,
            officialSpec = OfficialBroadcasterIntegration.findSpec(ch)
        )

        assertEquals(
            listOf(
                PlaybackSourceKind.VERIFIED_OFFICIAL_LIVE,
                PlaybackSourceKind.OFFICIAL_HLS,
                PlaybackSourceKind.OFFICIAL_YOUTUBE_EMBED,
                PlaybackSourceKind.OFFICIAL_PORTAL
            ),
            chain.map { it.kind }
        )
        assertEquals(1, MultiSourcePlaybackManager.nextInAppCandidateIndex(chain, 0))
        assertEquals(2, MultiSourcePlaybackManager.nextInAppCandidateIndex(chain, 1))
        assertNull(MultiSourcePlaybackManager.nextInAppCandidateIndex(chain, 2))
    }

    @Test
    fun `ATN Music skips dead 404 HLS and exposes Official YouTube and Official Portal`() {
        val allBd = BundledGlobalCatalog.bangladeshLiveChannels + BundledGlobalCatalog.bangladeshPendingDirectory
        val atnMusic = allBd.first { it.id == "iptv_ATNMusic_bd" }

        assertTrue(atnMusic.isHttp404)
        assertTrue(atnMusic.isPermanentError)
        assertTrue(atnMusic.hasOfficialYouTubeChannel)

        val chain = MultiSourcePlaybackManager.buildSourceChain(
            channel = atnMusic,
            officialSpec = OfficialBroadcasterIntegration.findSpec(atnMusic)
        )
        assertEquals(
            listOf(
                PlaybackSourceKind.OFFICIAL_YOUTUBE_EMBED,
                PlaybackSourceKind.OFFICIAL_PORTAL
            ),
            chain.map { it.kind }
        )
    }

    @Test
    fun `re-audited BD catalog removes stale UNPLAYABLE video IDs and reclassifies dead HLS`() {
        val live = BundledGlobalCatalog.bangladeshLiveChannels
        val pending = BundledGlobalCatalog.bangladeshPendingDirectory

        // Recovered live HLS streams (verified HTTP 200 #EXTM3U) must be in active list
        assertTrue(live.any { it.id == "iptv_M3UWorld4K_bd" })
        assertTrue(live.any { it.id == "iptv_MatribhumiTV_bd" })
        // Dead HLS streams confirmed HTTP 404 must NOT sit in live active list
        assertTrue(live.none { it.id == "iptv_MadaniChannelBangla_bd" })
        assertTrue(live.none { it.id == "iptv_NANTV_bd" })
        assertTrue(pending.first { it.id == "iptv_MadaniChannelBangla_bd" }.isHttp404)
        assertTrue(pending.first { it.id == "iptv_NANTV_bd" }.isHttp404)

        // Rotated / UNPLAYABLE video IDs cleared so channel live_stream embed resolves fresh live broadcasts
        for (id in listOf("iptv_ATNNews_bd", "iptv_Channel1News_bd", "iptv_DBCNews_bd", "iptv_JamunaTV_bd")) {
            val ch = live.first { it.id == id }
            assertEquals("$id must clear stale videoId", "", ch.youtubeVideoId)
            assertTrue("$id must retain official channelId", ch.youtubeChannelId.startsWith("UC"))
            assertTrue("$id streamUrl must point to channel /live", ch.streamUrl.endsWith("/live"))
        }

        // T Sports stale video ID cleared while preserving official portal + YouTube channel
        val tSports = pending.first { it.id == "iptv_TSports_bd" }
        assertEquals("", tSports.youtubeVideoId)
        assertEquals("UC2t9imwIR7xlDfma3CmRKJQ", tSports.youtubeChannelId)
    }

    @Test
    fun `runtime status sync and truthful unplayed fallback prevent fake Working labels`() {
        val ch = BundledGlobalCatalog.bangladeshLiveChannels.first { it.id == "iptv_AnandaTV_bd" }

        assertNull(PlaybackRuntimeState.runtimeStatusFor(ch.id))
        assertNull(MultiSourcePlaybackManager.resolveDisplayStatus(ch, null))

        PlaybackRuntimeState.updateChannelRuntimeStatus(ch.id, LivePlaybackStatus.CONNECTING)
        assertEquals(LivePlaybackStatus.CONNECTING, PlaybackRuntimeState.runtimeStatusFor(ch.id))

        PlaybackRuntimeState.updateChannelRuntimeStatus(ch.id, LivePlaybackStatus.PLAYING)
        assertEquals(
            LivePlaybackStatus.PLAYING,
            MultiSourcePlaybackManager.resolveDisplayStatus(ch, PlaybackRuntimeState.runtimeStatusFor(ch.id))
        )

        PlaybackRuntimeState.updateChannelRuntimeStatus(ch.id, LivePlaybackStatus.OFFLINE)
        assertEquals(
            LivePlaybackStatus.OFFLINE,
            MultiSourcePlaybackManager.resolveDisplayStatus(ch, PlaybackRuntimeState.runtimeStatusFor(ch.id))
        )
    }

    @Test
    fun `clean Bengali user-facing messages omit raw developer error codes`() {
        val yt152 = classifyYouTubeErrorInfo(152)
        assertFalse(yt152.userTitleBn.contains("152"))
        assertFalse(yt152.userMessageBn.contains("152"))
        assertTrue(yt152.isEmbedRestricted)
        assertFalse(yt152.canFallbackToChannelLive)

        val yt153 = classifyYouTubeErrorInfo(153)
        assertFalse(yt153.userMessageBn.contains("153"))

        val hls404 = MultiSourcePlaybackManager.classifyFailure(
            httpStatusCode = 404,
            errorCode = 2004,
            errorCodeName = "ERROR_CODE_IO_BAD_HTTP_STATUS",
            hasYouTubeFallback = true
        )
        assertFalse(hls404.userMessageBn.contains("404"))
        assertFalse(hls404.userMessageBn.contains("ERROR_CODE"))
        assertTrue(hls404.developerDetail.contains("http=404"))
        assertTrue(hls404.shouldTryNextSource)
        assertNotNull(hls404.userTitleBn)
    }
}
