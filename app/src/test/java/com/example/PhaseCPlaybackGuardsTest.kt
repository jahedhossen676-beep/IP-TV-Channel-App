package com.example

import com.example.ui.screens.player.isSameChannelIdentity
import com.example.ui.screens.player.shouldRetryAfterHeaderLoad
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhaseCPlaybackGuardsTest {

    @Test
    fun retry403_allowedOnlyWhenApiWasNotLoadedAndHeadersFoundForSameChannel() {
        assertTrue(
            shouldRetryAfterHeaderLoad(
                hadApiLoaded = false,
                hasFoundHeaders = true,
                isSameChannel = true
            )
        )
    }

    @Test
    fun retry403_blockedWhenApiWasAlreadyLoaded() {
        assertFalse(
            shouldRetryAfterHeaderLoad(
                hadApiLoaded = true,
                hasFoundHeaders = true,
                isSameChannel = true
            )
        )
    }

    @Test
    fun retry403_blockedWhenNoHeadersFound() {
        assertFalse(
            shouldRetryAfterHeaderLoad(
                hadApiLoaded = false,
                hasFoundHeaders = false,
                isSameChannel = true
            )
        )
    }

    @Test
    fun retry403_blockedWhenChannelChangedDuringAsyncHeaderLoad() {
        assertFalse(
            shouldRetryAfterHeaderLoad(
                hadApiLoaded = false,
                hasFoundHeaders = true,
                isSameChannel = false
            )
        )
    }

    @Test
    fun channelIdentity_matchesNormalizedSameChannelAndUrl() {
        assertTrue(
            isSameChannelIdentity(
                expectedChannelId = "iptv_MTV_in",
                expectedStreamUrl = "https://cdn.example.in/mtv/playlist.m3u8",
                activeChannelId = " iptv_MTV_in ",
                activeStreamUrl = "HTTPS://CDN.EXAMPLE.IN/mtv/playlist.m3u8 "
            )
        )
    }

    @Test
    fun channelIdentity_rejectsDifferentChannelIdEvenIfSameUrl() {
        assertFalse(
            isSameChannelIdentity(
                expectedChannelId = "iptv_ChannelA_bd",
                expectedStreamUrl = "https://cdn.example.com/live.m3u8",
                activeChannelId = "iptv_ChannelB_bd",
                activeStreamUrl = "https://cdn.example.com/live.m3u8"
            )
        )
    }

    @Test
    fun channelIdentity_rejectsSameChannelWhenSwitchedToDifferentMirrorUrl() {
        assertFalse(
            isSameChannelIdentity(
                expectedChannelId = "iptv_ChannelA_bd",
                expectedStreamUrl = "https://primary.example.com/live.m3u8",
                activeChannelId = "iptv_ChannelA_bd",
                activeStreamUrl = "https://mirror.example.com/live.m3u8"
            )
        )
    }

    @Test
    fun channelIdentity_rejectsBlankChannelOrUrl() {
        assertFalse(
            isSameChannelIdentity(
                expectedChannelId = "",
                expectedStreamUrl = "https://cdn.example.com/live.m3u8",
                activeChannelId = "",
                activeStreamUrl = "https://cdn.example.com/live.m3u8"
            )
        )
        assertFalse(
            isSameChannelIdentity(
                expectedChannelId = "iptv_ChannelA_bd",
                expectedStreamUrl = "   ",
                activeChannelId = "iptv_ChannelA_bd",
                activeStreamUrl = "   "
            )
        )
    }
}
