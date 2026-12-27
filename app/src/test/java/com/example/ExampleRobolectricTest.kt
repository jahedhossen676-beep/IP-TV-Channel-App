package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.FavoriteChannel
import com.example.data.model.PlaybackMethod
import com.example.data.model.WatchHistoryEntry
import com.example.data.model.toChannel
import com.example.data.preferences.GuestLocalStorageCodec
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun `guest local storage codec round-trips favorites and watch history with YouTube Live fields`() {
    val now = Timestamp(1_760_000_000L, 0)
    val favs = listOf(
      FavoriteChannel(
        id = "yt_somoy",
        channelId = "yt_somoy",
        channelName = "Somoy TV",
        logoUrl = "https://example.com/somoy.png",
        countryCode = "BD",
        countryName = "Bangladesh",
        category = "News TV",
        language = "Bengali",
        streamUrl = "https://www.youtube.com/watch?v=abc123def45",
        streamFormat = "YOUTUBE",
        playbackMethod = PlaybackMethod.YOUTUBE_EMBED.value,
        youtubeChannelId = "UCxHoBXkY88Tb8z1Ssj6CWsQ",
        youtubeVideoId = "abc123def45",
        createdAt = now
      ),
      FavoriteChannel(
        id = "hls_btv",
        channelId = "hls_btv",
        channelName = "Sample HLS TV",
        countryCode = "BD",
        countryName = "Bangladesh",
        category = "National TV",
        language = "Bengali",
        streamUrl = "https://example.com/live.m3u8",
        streamFormat = "HLS",
        playbackMethod = PlaybackMethod.DIRECT_HLS.value,
        createdAt = now
      )
    )

    val decodedFavs = GuestLocalStorageCodec.decodeFavorites(GuestLocalStorageCodec.encodeFavorites(favs))
    assertEquals(2, decodedFavs.size)
    val ytFavCh = decodedFavs.first().toChannel()
    assertTrue("Decoded YouTube favorite must keep isYouTubeEmbed", ytFavCh.isYouTubeEmbed)
    assertTrue("Decoded YouTube favorite must stay playable", ytFavCh.isLivePlayable)
    assertEquals("UCxHoBXkY88Tb8z1Ssj6CWsQ", ytFavCh.youtubeChannelId)
    assertEquals("abc123def45", ytFavCh.youtubeVideoId)
    assertEquals(1_760_000_000L, decodedFavs.first().createdAt?.seconds)

    val history = listOf(
      WatchHistoryEntry(
        id = "yt_somoy",
        channelId = "yt_somoy",
        channelName = "Somoy TV",
        countryCode = "BD",
        countryName = "Bangladesh",
        category = "News TV",
        language = "Bengali",
        streamUrl = "https://www.youtube.com/watch?v=abc123def45",
        streamFormat = "YOUTUBE",
        playbackMethod = PlaybackMethod.YOUTUBE_EMBED.value,
        youtubeChannelId = "UCxHoBXkY88Tb8z1Ssj6CWsQ",
        youtubeVideoId = "abc123def45",
        watchCount = 4L,
        createdAt = now,
        updatedAt = Timestamp(1_760_001_000L, 0)
      )
    )
    val decodedHist = GuestLocalStorageCodec.decodeWatchHistory(GuestLocalStorageCodec.encodeWatchHistory(history))
    assertEquals(1, decodedHist.size)
    assertEquals(4L, decodedHist.first().watchCount)
    assertTrue(decodedHist.first().toChannel().isYouTubeEmbed)
    assertEquals(1_760_001_000L, decodedHist.first().updatedAt?.seconds)
    assertTrue(GuestLocalStorageCodec.decodeFavorites("{corrupt-json").isEmpty())
    assertTrue(GuestLocalStorageCodec.decodeWatchHistory(null).isEmpty())
  }
}
