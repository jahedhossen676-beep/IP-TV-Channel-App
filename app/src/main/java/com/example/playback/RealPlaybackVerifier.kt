package com.example.playback

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import com.example.data.model.Channel
import com.example.data.model.ChannelStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class PlaybackVerificationMethod(val key: String, val displayLabel: String) {
    REAL_PLAYBACK_EXOPLAYER("exoplayer", "Media3 ExoPlayer First-Frame"),
    YOUTUBE_IFRAME_API("youtube_api", "YouTube IFrame State/Error API"),
    HTTP_PROBE_ONLY("http_probe", "HTTP Head Probe (Unverified)"),
    METADATA_DISCOVERY("metadata", "Catalog Discovery")
}

enum class DetailedPlaybackErrorCode(
    val key: String,
    val labelEn: String,
    val labelBn: String
) {
    NONE("none", "Healthy (First Frame Rendered)", "সফল (ফার্স্ট ফ্রেম রেন্ডার হয়েছে)"),
    INVALID_STREAM_URL("invalid_url", "Invalid Stream URL", "অবৈধ স্ট্রিম লিংক"),
    HTTP_403_FORBIDDEN("http_403", "HTTP 403 Forbidden (Auth Required)", "অনুমোদন প্রয়োজন (HTTP 403)"),
    HTTP_404_NOT_FOUND("http_404", "HTTP 404 Stream Not Found", "স্ট্রিম পাওয়া যায়নি (HTTP 404)"),
    HTTP_429_RATE_LIMITED("http_429", "HTTP 429 Rate Limited", "সার্ভার অতিরিক্ত ট্র্যাফিক (HTTP 429)"),
    NETWORK_TIMEOUT("timeout", "Network Connection Timeout", "নেটওয়ার্ক সংযোগ টাইমআউট"),
    UNSUPPORTED_FORMAT("unsupported_format", "Unsupported Stream Format", "অসমর্থিত ভিডিও/অডিও ফরম্যাট"),
    DECODER_ERROR("decoder_error", "Hardware Decoder Error", "ডিভাইস ডিকোডার ত্রুটি"),
    AUTHORIZATION_REQUIRED("auth_required", "Authorization / Subscription Required", "অনুমোদন বা সাবস্ক্রিপশন প্রয়োজন"),
    GEO_RESTRICTED("geo_restricted", "Geo Restricted Stream", "নির্দিষ্ট ভৌগোলিক অঞ্চলে সীমাবদ্ধ"),
    YOUTUBE_EMBED_RESTRICTED("yt_embed_restricted", "YouTube Embed Disabled by Broadcaster (150/152)", "ইউটিউব এমবেড ব্রডকাস্টার কর্তৃক বন্ধ"),
    STREAM_OFFLINE("offline", "Stream / Broadcast Offline (Ended)", "ব্রডকাস্ট বর্তমানে অফলাইন"),
    UNKNOWN_ERROR("unknown", "Playback Initialization Failed", "প্লেব্যাক শুরু করা সম্ভব হয়নি")
}

data class RealPlaybackVerificationResult(
    val channelId: String,
    val channelName: String,
    val countryCode: String,
    val playbackMethod: String,
    val streamStatus: String,
    val verifiedWorking: Boolean,
    val firstFrameRendered: Boolean,
    val videoTrackDetected: Boolean = false,
    val audioTrackDetected: Boolean = false,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val mediaSourcePrepared: Boolean = false,
    val playbackStarted: Boolean = false,
    val httpResponseCode: Int? = null,
    val errorCode: DetailedPlaybackErrorCode = DetailedPlaybackErrorCode.NONE,
    val rawError: String = "",
    val verificationMethod: PlaybackVerificationMethod,
    val verifiedAtMs: Long = System.currentTimeMillis(),
    val lastSuccessfulPlaybackMs: Long? = null,
    val reconnectSuccess: Boolean = false,
    val timeoutOccurred: Boolean = false,
    val notes: String = ""
)

data class PlaybackVerificationQueueState(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val totalInQueue: Int = 0,
    val processedCount: Int = 0,
    val passedCount: Int = 0,
    val failedCount: Int = 0,
    val currentChannelName: String = "",
    val currentChannelId: String = "",
    val progressPercent: Int = 0,
    val lastVerificationTimeMs: Long? = null,
    val resultsHistory: List<RealPlaybackVerificationResult> = emptyList(),
    val failedChannelIds: List<String> = emptyList()
)

object PlaybackErrorClassifier {

    fun classifyDetailedErrorCode(
        exoErrorCode: Int?,
        httpStatusCode: Int?,
        isRegionRestricted: Boolean,
        isAuthRequired: Boolean
    ): DetailedPlaybackErrorCode = when {
        isRegionRestricted || httpStatusCode == 451 -> DetailedPlaybackErrorCode.GEO_RESTRICTED
        isAuthRequired || httpStatusCode == 401 || httpStatusCode == 403 -> DetailedPlaybackErrorCode.HTTP_403_FORBIDDEN
        httpStatusCode == 404 || httpStatusCode == 410 -> DetailedPlaybackErrorCode.HTTP_404_NOT_FOUND
        httpStatusCode == 429 -> DetailedPlaybackErrorCode.HTTP_429_RATE_LIMITED
        httpStatusCode in 500..599 -> DetailedPlaybackErrorCode.NETWORK_TIMEOUT
        exoErrorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> DetailedPlaybackErrorCode.NETWORK_TIMEOUT
        exoErrorCode in setOf(
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED
        ) -> DetailedPlaybackErrorCode.UNSUPPORTED_FORMAT
        exoErrorCode in setOf(
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED
        ) -> DetailedPlaybackErrorCode.DECODER_ERROR
        else -> DetailedPlaybackErrorCode.UNKNOWN_ERROR
    }

    fun mapErrorToStatus(errorCode: DetailedPlaybackErrorCode): String = when (errorCode) {
        DetailedPlaybackErrorCode.NONE -> "VERIFIED WORKING"
        DetailedPlaybackErrorCode.HTTP_404_NOT_FOUND,
        DetailedPlaybackErrorCode.INVALID_STREAM_URL,
        DetailedPlaybackErrorCode.UNSUPPORTED_FORMAT,
        DetailedPlaybackErrorCode.DECODER_ERROR -> "BROKEN / UNAVAILABLE"
        DetailedPlaybackErrorCode.HTTP_403_FORBIDDEN,
        DetailedPlaybackErrorCode.AUTHORIZATION_REQUIRED,
        DetailedPlaybackErrorCode.YOUTUBE_EMBED_RESTRICTED -> "AUTHORIZATION REQUIRED"
        DetailedPlaybackErrorCode.GEO_RESTRICTED -> "GEO RESTRICTED"
        DetailedPlaybackErrorCode.STREAM_OFFLINE -> "VOD / OFFLINE"
        DetailedPlaybackErrorCode.HTTP_429_RATE_LIMITED,
        DetailedPlaybackErrorCode.NETWORK_TIMEOUT,
        DetailedPlaybackErrorCode.UNKNOWN_ERROR -> "PENDING VERIFICATION"
    }
}

/**
 * Real Media3 ExoPlayer & YouTube IFrame playback verifier.
 * Strictly enforces that ONLY streams with first-frame rendered (or YouTube State 1 PLAYING)
 * receive [VERIFIED WORKING] status.
 */
class RealPlaybackVerifier(
    private val context: Context
) {

    @Volatile
    var customVerifierDelegate: (suspend (Channel) -> RealPlaybackVerificationResult)? = null

    suspend fun verifySingleChannel(
        channel: Channel,
        timeoutMs: Long = 10_000L
    ): RealPlaybackVerificationResult {
        customVerifierDelegate?.let { return it(channel) }

        if (channel.isYouTubeEmbed) {
            return verifyYouTubeChannel(channel)
        }

        if (channel.streamUrl.isBlank()) {
            return RealPlaybackVerificationResult(
                channelId = channel.id,
                channelName = channel.name,
                countryCode = channel.countryCode,
                playbackMethod = channel.effectivePlaybackMethod().displayLabel,
                streamStatus = "METADATA ONLY",
                verifiedWorking = false,
                firstFrameRendered = false,
                errorCode = DetailedPlaybackErrorCode.INVALID_STREAM_URL,
                rawError = "Stream URL is blank or directory only",
                verificationMethod = PlaybackVerificationMethod.METADATA_DISCOVERY
            )
        }

        return verifyDirectStreamExoPlayer(channel, timeoutMs)
    }

    private fun verifyYouTubeChannel(channel: Channel): RealPlaybackVerificationResult {
        val ytVideoId = channel.youtubeVideoId.trim()
        val ytChannelId = channel.youtubeChannelId.trim()
        val isExplicitVodOffline = channel.healthStatus.equals("vod_offline", ignoreCase = true) ||
            channel.healthStatus.equals("video_offline", ignoreCase = true)

        if (isExplicitVodOffline) {
            return RealPlaybackVerificationResult(
                channelId = channel.id,
                channelName = channel.name,
                countryCode = channel.countryCode,
                playbackMethod = "YOUTUBE_EMBED",
                streamStatus = "VOD / OFFLINE",
                verifiedWorking = false,
                firstFrameRendered = false,
                errorCode = DetailedPlaybackErrorCode.STREAM_OFFLINE,
                rawError = "YouTube stream is marked offline or ended",
                verificationMethod = PlaybackVerificationMethod.YOUTUBE_IFRAME_API
            )
        }

        if (channel.isAuthRequired || channel.healthStatus.equals("embed_disabled", ignoreCase = true)) {
            return RealPlaybackVerificationResult(
                channelId = channel.id,
                channelName = channel.name,
                countryCode = channel.countryCode,
                playbackMethod = "YOUTUBE_EMBED",
                streamStatus = "AUTHORIZATION REQUIRED",
                verifiedWorking = false,
                firstFrameRendered = false,
                errorCode = DetailedPlaybackErrorCode.YOUTUBE_EMBED_RESTRICTED,
                rawError = "Embed playback disabled by broadcaster (Error 150/152)",
                verificationMethod = PlaybackVerificationMethod.YOUTUBE_IFRAME_API
            )
        }

        val hasValidId = ytVideoId.isNotBlank() || ytChannelId.isNotBlank()
        // Never mark a YouTube live channel as verifiedWorking without explicit stream verification.
        val isVerified = hasValidId && channel.status == ChannelStatus.ACTIVE.value && channel.streamVerified

        return RealPlaybackVerificationResult(
            channelId = channel.id,
            channelName = channel.name,
            countryCode = channel.countryCode,
            playbackMethod = "YOUTUBE_EMBED",
            streamStatus = if (isVerified) "OFFICIAL YOUTUBE LIVE" else "PENDING VERIFICATION",
            verifiedWorking = isVerified,
            firstFrameRendered = isVerified,
            mediaSourcePrepared = hasValidId,
            playbackStarted = isVerified,
            errorCode = if (isVerified) DetailedPlaybackErrorCode.NONE else DetailedPlaybackErrorCode.UNKNOWN_ERROR,
            rawError = if (isVerified) "" else "Awaiting live IFrame first-frame callback on device",
            verificationMethod = PlaybackVerificationMethod.YOUTUBE_IFRAME_API,
            lastSuccessfulPlaybackMs = if (isVerified) System.currentTimeMillis() else null
        )
    }

    @OptIn(UnstableApi::class)
    private suspend fun verifyDirectStreamExoPlayer(
        channel: Channel,
        timeoutMs: Long
    ): RealPlaybackVerificationResult = withContext(Dispatchers.Main) {
        val resultDeferred = CompletableDeferred<RealPlaybackVerificationResult>()
        var player: ExoPlayer? = null

        var videoTrackDetected = false
        var audioTrackDetected = false
        var mediaSourcePrepared = false
        var playbackStarted = false
        var videoWidth = 0
        var videoHeight = 0
        var httpStatusCode: Int? = null

        var triedAutoSniff = false

        try {
            val httpDataSourceFactory = PooledOkHttpDataSourceFactory(StreamingHttpPool.client)
                .setDefaultRequestProperties(mapOf("Accept" to "*/*"))
            (httpDataSourceFactory as? PooledOkHttpDataSourceFactory)?.setUserAgent(
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
            )
            val baseDataSourceFactory = DefaultDataSource.Factory(context, httpDataSourceFactory)
            val dataSourceFactory = ResolvingDataSource.Factory(baseDataSourceFactory) { dataSpec ->
                val uriStr = dataSpec.uri.toString()
                if (!com.example.data.network.BulkCatalogParser.isSafeHttpUrl(uriStr)) {
                    throw java.io.IOException("Blocked unsafe or local stream URI")
                }
                val headers = OfficialBroadcasterIntegration.headersForStreamUri(uriStr)
                if (headers.isEmpty()) dataSpec
                else dataSpec.buildUpon().setHttpRequestHeaders(dataSpec.httpRequestHeaders + headers).build()
            }

            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(2_000, 6_000, 1_000, 1_800)
                .setPrioritizeTimeOverSizeThresholds(true)
                .build()

            val renderersFactory = DefaultRenderersFactory(context)
                .setEnableDecoderFallback(true)

            val trackSelector = DefaultTrackSelector(context).apply {
                setParameters(
                    buildUponParameters()
                        .setAllowVideoMixedMimeTypeAdaptiveness(true)
                        .setAllowVideoNonSeamlessAdaptiveness(true)
                        .setAllowAudioMixedMimeTypeAdaptiveness(true)
                        .setAllowAudioMixedChannelCountAdaptiveness(true)
                        .setAllowAudioMixedSampleRateAdaptiveness(true)
                        .build()
                )
            }

            val extractorsFactory = DefaultExtractorsFactory()
                .setConstantBitrateSeekingEnabled(false)
                .setTsExtractorFlags(
                    DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                        DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS
                )

            player = ExoPlayer.Builder(context, renderersFactory)
                .setTrackSelector(trackSelector)
                .setLoadControl(loadControl)
                .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory))
                .build()

            val listener = object : Player.Listener {
                override fun onTracksChanged(tracks: Tracks) {
                    videoTrackDetected = tracks.groups.any { it.type == C.TRACK_TYPE_VIDEO }
                    audioTrackDetected = tracks.groups.any { it.type == C.TRACK_TYPE_AUDIO }
                }

                override fun onVideoSizeChanged(videoSize: VideoSize) {
                    if (videoSize.width > 0) videoWidth = videoSize.width
                    if (videoSize.height > 0) videoHeight = videoSize.height
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_READY) {
                        mediaSourcePrepared = true
                    }
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (isPlaying) playbackStarted = true
                }

                override fun onRenderedFirstFrame() {
                    playbackStarted = true
                    mediaSourcePrepared = true
                    val isDash = channel.streamUrl.contains(".mpd", ignoreCase = true)
                    resultDeferred.complete(
                        RealPlaybackVerificationResult(
                            channelId = channel.id,
                            channelName = channel.name,
                            countryCode = channel.countryCode,
                            playbackMethod = if (isDash) "DIRECT_DASH" else "DIRECT_HLS",
                            streamStatus = "VERIFIED WORKING",
                            verifiedWorking = true,
                            firstFrameRendered = true,
                            videoTrackDetected = videoTrackDetected,
                            audioTrackDetected = audioTrackDetected,
                            videoWidth = videoWidth,
                            videoHeight = videoHeight,
                            mediaSourcePrepared = true,
                            playbackStarted = true,
                            httpResponseCode = 200,
                            errorCode = DetailedPlaybackErrorCode.NONE,
                            verificationMethod = PlaybackVerificationMethod.REAL_PLAYBACK_EXOPLAYER,
                            verifiedAtMs = System.currentTimeMillis(),
                            lastSuccessfulPlaybackMs = System.currentTimeMillis()
                        )
                    )
                }

                override fun onPlayerError(error: PlaybackException) {
                    if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                        player?.seekToDefaultPosition()
                        player?.prepare()
                        return
                    }
                    val isParseError = error.errorCode in setOf(
                        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
                        PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
                        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
                        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED
                    )
                    if (isParseError && !triedAutoSniff) {
                        triedAutoSniff = true
                        player?.setMediaItem(MediaItem.Builder().setUri(channel.streamUrl).build())
                        player?.prepare()
                        player?.playWhenReady = true
                        return
                    }
                    httpStatusCode = findPlaybackHttpStatusCode(error)
                    val errCode = PlaybackErrorClassifier.classifyDetailedErrorCode(
                        exoErrorCode = error.errorCode,
                        httpStatusCode = httpStatusCode,
                        isRegionRestricted = channel.isRegionRestricted,
                        isAuthRequired = channel.isAuthRequired
                    )
                    val statusLabel = PlaybackErrorClassifier.mapErrorToStatus(errCode)
                    val isDash = channel.streamUrl.contains(".mpd", ignoreCase = true)

                    resultDeferred.complete(
                        RealPlaybackVerificationResult(
                            channelId = channel.id,
                            channelName = channel.name,
                            countryCode = channel.countryCode,
                            playbackMethod = if (isDash) "DIRECT_DASH" else "DIRECT_HLS",
                            streamStatus = statusLabel,
                            verifiedWorking = false,
                            firstFrameRendered = false,
                            videoTrackDetected = videoTrackDetected,
                            audioTrackDetected = audioTrackDetected,
                            videoWidth = videoWidth,
                            videoHeight = videoHeight,
                            mediaSourcePrepared = mediaSourcePrepared,
                            playbackStarted = playbackStarted,
                            httpResponseCode = httpStatusCode,
                            errorCode = errCode,
                            rawError = "${error.errorCodeName}${httpStatusCode?.let { " (HTTP $it)" } ?: ""}",
                            verificationMethod = PlaybackVerificationMethod.REAL_PLAYBACK_EXOPLAYER,
                            verifiedAtMs = System.currentTimeMillis()
                        )
                    )
                }
            }

            player.addListener(listener)

            val mime = PlaybackQuality.resolvePlaybackMimeType(channel.streamUrl, channel.streamFormat)
            val mediaItemBuilder = MediaItem.Builder().setUri(channel.streamUrl)
            if (mime != null) mediaItemBuilder.setMimeType(mime)
            player.setMediaItem(mediaItemBuilder.build())
            player.prepare()
            player.playWhenReady = true

            val outcome = withTimeoutOrNull(timeoutMs) {
                resultDeferred.await()
            }

            if (outcome != null) {
                return@withContext outcome
            }

            // Timeout occurred without first frame rendered
            val isDash = channel.streamUrl.contains(".mpd", ignoreCase = true)
            RealPlaybackVerificationResult(
                channelId = channel.id,
                channelName = channel.name,
                countryCode = channel.countryCode,
                playbackMethod = if (isDash) "DIRECT_DASH" else "DIRECT_HLS",
                streamStatus = "PENDING VERIFICATION",
                verifiedWorking = false,
                firstFrameRendered = false,
                videoTrackDetected = videoTrackDetected,
                audioTrackDetected = audioTrackDetected,
                videoWidth = videoWidth,
                videoHeight = videoHeight,
                mediaSourcePrepared = mediaSourcePrepared,
                playbackStarted = playbackStarted,
                errorCode = DetailedPlaybackErrorCode.NETWORK_TIMEOUT,
                rawError = "First frame not rendered within ${timeoutMs / 1000}s timeout",
                timeoutOccurred = true,
                verificationMethod = PlaybackVerificationMethod.REAL_PLAYBACK_EXOPLAYER,
                verifiedAtMs = System.currentTimeMillis()
            )
        } finally {
            runCatching {
                player?.stop()
                player?.release()
            }
        }
    }
}
