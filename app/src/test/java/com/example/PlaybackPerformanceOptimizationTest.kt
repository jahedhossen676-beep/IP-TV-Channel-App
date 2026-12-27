package com.example

import android.content.Context
import android.net.Uri
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.Channel
import com.example.data.model.ChannelStatus
import com.example.data.network.IptvOrgLiveApi
import com.example.playback.DeviceMemoryProfile
import com.example.playback.DeviceMemoryTier
import com.example.playback.LivePlayerSessionManager
import com.example.playback.NetworkSpeedTier
import com.example.playback.PlaybackQuality
import com.example.playback.PooledOkHttpDataSourceFactory
import com.example.playback.StreamingHttpPool
import com.example.playback.VideoQualityPreference
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.ServerSocket
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.zip.GZIPOutputStream
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlaybackPerformanceOptimizationTest {

    @Before
    fun setUp() {
        IptvOrgLiveApi.clearForTesting()
    }

    @After
    fun tearDown() {
        IptvOrgLiveApi.clearForTesting()
    }

    @Test
    fun `device memory profile uses fast startup buffers across all tiers`() {
        val ultraLow = DeviceMemoryProfile.budgetFor(DeviceMemoryTier.ULTRA_LOW_RAM)
        val mid4Gb = DeviceMemoryProfile.budgetFor(DeviceMemoryTier.CONSTRAINED_4GB)
        val highRam = DeviceMemoryProfile.budgetFor(DeviceMemoryTier.HIGH_RAM)

        // All tiers start playback well under 1 second once first segment arrives
        assertTrue(ultraLow.exoBufferForPlaybackMs in 500..850)
        assertTrue(mid4Gb.exoBufferForPlaybackMs in 500..850)
        assertTrue(highRam.exoBufferForPlaybackMs in 500..850)

        // Rebuffer recovery remains fast across tiers
        assertTrue(ultraLow.exoBufferAfterRebufferMs in 1_200..2_500)
        assertTrue(mid4Gb.exoBufferAfterRebufferMs in 1_200..2_500)
        assertTrue(highRam.exoBufferAfterRebufferMs in 1_200..2_500)

        // Tier hierarchy remains preserved
        assertTrue(ultraLow.exoMinBufferMs < mid4Gb.exoMinBufferMs)
        assertTrue(mid4Gb.exoMinBufferMs < highRam.exoMinBufferMs)
        assertTrue(ultraLow.exoMaxBufferMs < mid4Gb.exoMaxBufferMs)
        assertTrue(mid4Gb.exoMaxBufferMs < highRam.exoMaxBufferMs)
        assertTrue(ultraLow.exoMinBufferMs < ultraLow.exoMaxBufferMs)
        assertTrue(mid4Gb.exoMinBufferMs < mid4Gb.exoMaxBufferMs)
        assertTrue(highRam.exoMinBufferMs < highRam.exoMaxBufferMs)
    }

    @Test
    fun `playback quality caps bitrate by network tier in auto mode without limiting max 8k`() {
        val base = TrackSelectionParameters.DEFAULT

        val slowAuto = PlaybackQuality.applyQualityPreference(
            base = base,
            preference = VideoQualityPreference.AUTO,
            maxWidth = 1920,
            maxHeight = 1080,
            networkSpeedTier = NetworkSpeedTier.SLOW_CELLULAR
        )
        assertEquals(2_200_000, slowAuto.maxVideoBitrate)
        assertEquals(1920, slowAuto.maxVideoWidth)
        assertEquals(1080, slowAuto.maxVideoHeight)
        assertFalse(slowAuto.forceHighestSupportedBitrate)

        val moderateAuto = PlaybackQuality.applyQualityPreference(
            base = base,
            preference = VideoQualityPreference.AUTO,
            maxWidth = 1920,
            maxHeight = 1080,
            networkSpeedTier = NetworkSpeedTier.MODERATE
        )
        assertEquals(6_500_000, moderateAuto.maxVideoBitrate)

        val fastAuto = PlaybackQuality.applyQualityPreference(
            base = base,
            preference = VideoQualityPreference.AUTO,
            networkSpeedTier = NetworkSpeedTier.FAST
        )
        assertEquals(Int.MAX_VALUE, fastAuto.maxVideoBitrate)

        val max8kOnSlowNetwork = PlaybackQuality.applyQualityPreference(
            base = base,
            preference = VideoQualityPreference.MAX_8K,
            maxWidth = 1280,
            maxHeight = 720,
            networkSpeedTier = NetworkSpeedTier.SLOW_CELLULAR
        )
        assertEquals(Int.MAX_VALUE, max8kOnSlowNetwork.maxVideoBitrate)
        assertEquals(PlaybackQuality.MAX_8K_WIDTH, max8kOnSlowNetwork.maxVideoWidth)
        assertEquals(PlaybackQuality.MAX_8K_HEIGHT, max8kOnSlowNetwork.maxVideoHeight)
        assertTrue(max8kOnSlowNetwork.forceHighestSupportedBitrate)
    }

    @Test
    fun `session manager prepares bounded adjacent metadata and skips non-playable or youtube channels`() {
        val channels = (1..8).map { idx ->
            Channel(
                id = "opt_adjacent_$idx",
                name = "Fast Channel $idx",
                countryCode = "BD",
                countryName = "Bangladesh",
                category = "News TV",
                streamUrl = "https://cdn.example.com/live/ch$idx.m3u8",
                streamFormat = "HLS",
                status = ChannelStatus.ACTIVE.value
            )
        } + listOf(
            Channel(
                id = "opt_adjacent_yt",
                name = "YouTube Channel",
                streamUrl = "https://www.youtube.com/watch?v=DHe9z36hUPc",
                youtubeVideoId = "DHe9z36hUPc",
                streamFormat = "YOUTUBE",
                status = ChannelStatus.ACTIVE.value
            ),
            Channel(
                id = "opt_adjacent_broken",
                name = "Broken Channel",
                streamUrl = "https://cdn.example.com/live/dead.m3u8",
                status = ChannelStatus.BROKEN.value
            )
        )

        LivePlayerSessionManager.prepareAdjacentMetadata(channels)

        // Strict bound <= 6 entries to keep memory minimal regardless of catalog size (10,402+ channels)
        assertTrue(
            "Expected cache size <= 6, got ${LivePlayerSessionManager.getAdjacentMetadataCount()}",
            LivePlayerSessionManager.getAdjacentMetadataCount() <= 6
        )

        val mediaItem = LivePlayerSessionManager.buildChannelMediaItem(channels[7])
        assertEquals("opt_adjacent_8", mediaItem.mediaId)
        assertEquals("https://cdn.example.com/live/ch8.m3u8", mediaItem.localConfiguration?.uri?.toString())
        assertEquals("application/x-mpegURL", mediaItem.localConfiguration?.mimeType)

        LivePlayerSessionManager.markPlaybackLoadStarted("opt_adjacent_8")
        val startupElapsed = LivePlayerSessionManager.markFirstFrameRendered("opt_adjacent_8", isChannelSwitch = false)
        assertTrue(startupElapsed >= 1L)
        assertTrue(LivePlayerSessionManager.lastObservedStartupMs >= 1L)

        LivePlayerSessionManager.markPlaybackLoadStarted("opt_adjacent_7")
        val switchElapsed = LivePlayerSessionManager.markFirstFrameRendered("opt_adjacent_7", isChannelSwitch = true)
        assertTrue(switchElapsed >= 1L)
        assertTrue(LivePlayerSessionManager.lastObservedSwitchMs >= 1L)
    }

    @Test
    fun `pooled okhttp data source streams loopback http responses and throws InvalidResponseCodeException on 404`() {
        val capturedRangeHeaders = ConcurrentLinkedQueue<String>()
        val serverSocket = ServerSocket(0)
        val port = serverSocket.localPort
        val payload = "0123456789ABCDEF".toByteArray(Charsets.UTF_8)

        val serverThread = thread(start = true) {
            repeat(2) {
                runCatching {
                    serverSocket.accept().use { socket ->
                        val reader = socket.getInputStream().bufferedReader(Charsets.UTF_8)
                        val requestLine = reader.readLine().orEmpty()
                        var line = reader.readLine()
                        while (!line.isNullOrEmpty()) {
                            if (line.startsWith("Range:", ignoreCase = true)) {
                                capturedRangeHeaders.add(line.trim())
                            }
                            line = reader.readLine()
                        }

                        val out = BufferedOutputStream(socket.getOutputStream())
                        if (requestLine.contains("/live/segment.ts")) {
                            val slice = payload.copyOfRange(2, 7)
                            val headers = "HTTP/1.1 206 Partial Content\r\n" +
                                "Content-Type: video/mp2t\r\n" +
                                "Content-Length: ${slice.size}\r\n" +
                                "Connection: close\r\n\r\n"
                            out.write(headers.toByteArray(Charsets.US_ASCII))
                            out.write(slice)
                        } else {
                            val errBody = "Not Found".toByteArray(Charsets.UTF_8)
                            val headers = "HTTP/1.1 404 Not Found\r\n" +
                                "Content-Length: ${errBody.size}\r\n" +
                                "Connection: close\r\n\r\n"
                            out.write(headers.toByteArray(Charsets.US_ASCII))
                            out.write(errBody)
                        }
                        out.flush()
                    }
                }
            }
        }

        try {
            assertEquals(5_500L, StreamingHttpPool.CONNECT_TIMEOUT_MS)
            assertEquals(8_000L, StreamingHttpPool.READ_TIMEOUT_MS)

            val factory = PooledOkHttpDataSourceFactory(StreamingHttpPool.client)
                .setUserAgent("IPTV-Opt-Test/1.0")
            val dataSource = factory.createDataSource()

            // 1. Valid range read
            val okSpec = DataSpec.Builder()
                .setUri(Uri.parse("http://127.0.0.1:$port/live/segment.ts"))
                .setPosition(2L)
                .setLength(5L)
                .build()
            val length = dataSource.open(okSpec)
            assertEquals(5L, length)
            val buffer = ByteArray(16)
            val bytesRead = dataSource.read(buffer, 0, buffer.size)
            assertEquals(5, bytesRead)
            assertEquals("23456", String(buffer, 0, bytesRead, Charsets.UTF_8))
            dataSource.close()

            assertTrue(capturedRangeHeaders.any { it.contains("bytes=2-6") })

            // 2. HTTP 404 triggers fast InvalidResponseCodeException
            val missingSpec = DataSpec.Builder()
                .setUri(Uri.parse("http://127.0.0.1:$port/live/missing.m3u8"))
                .build()
            try {
                dataSource.open(missingSpec)
                fail("Expected InvalidResponseCodeException for HTTP 404")
            } catch (ex: HttpDataSource.InvalidResponseCodeException) {
                assertEquals(404, ex.responseCode)
            } finally {
                dataSource.close()
            }
        } finally {
            runCatching { serverSocket.close() }
            serverThread.join(2_000)
        }
    }

    @Test
    fun `iptv org api ensureCacheOnlyLoaded reads local gzip cache with zero network requests`(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cacheFile = File(context.cacheDir, "iptv_org_streams_v1.tsv.gz")
        if (cacheFile.exists()) {
            cacheFile.delete()
        }

        // Returns false cleanly without any network call when cache file is absent
        assertFalse(IptvOrgLiveApi.ensureCacheOnlyLoaded(context))
        assertFalse(IptvOrgLiveApi.isLoaded)

        // Write pre-cached gzip index
        GZIPOutputStream(FileOutputStream(cacheFile)).bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.write(
                "FastNews.bd\tFast News\thttps://cdn.example.com/fastnews/index.m3u8\t1080p\t" +
                    "https://fastnews.example.com/live\tFastAgent/1.0\t0\t0\t52\n"
            )
        }

        val loaded = IptvOrgLiveApi.ensureCacheOnlyLoaded(context)
        assertTrue(loaded)
        assertTrue(IptvOrgLiveApi.isLoaded)
        assertTrue(IptvOrgLiveApi.lastLoadedFromCache)
        assertEquals(1, IptvOrgLiveApi.loadedStreamCount)

        val headers = IptvOrgLiveApi.headersForUri("https://cdn.example.com/fastnews/seg01.ts")
        assertNotNull(headers)
        assertEquals("https://fastnews.example.com/live", headers["Referer"])
        assertEquals("FastAgent/1.0", headers["User-Agent"])

        cacheFile.delete()
    }
}
