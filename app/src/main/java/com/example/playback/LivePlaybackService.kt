package com.example.playback

import android.app.PendingIntent
import android.content.Intent
import android.media.audiofx.LoudnessEnhancer
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.DefaultLivePlaybackSpeedControl
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.MainActivity
import kotlin.math.min

private val PERMANENT_HTTP_ERRORS = setOf(400, 401, 403, 404, 410, 451)

fun findPlaybackHttpStatusCode(throwable: Throwable?): Int? {
    var current = throwable
    var depth = 0
    while (current != null && depth < 6) {
        if (current is androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) {
            return current.responseCode
        }
        current = current.cause
        depth++
    }
    return null
}

/**
 * Play-policy-compliant foreground MediaSessionService keeping live TV playback alive
 * when the user leaves the app, enters Picture-in-Picture, or turns off the screen.
 * Configured with HTTP/2 connection pooling, fast live-edge buffers, responsive ABR step-down,
 * decoder fallback, uncapped video selection up to 8K UHD, and automatic transient retry backoff.
 */
@OptIn(UnstableApi::class)
class LivePlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var enhancerSessionId: Int = C.AUDIO_SESSION_ID_UNSET

    private fun applyLoudnessBoost(audioSessionId: Int, boostPercent: Int) {
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId == 0) return
        runCatching {
            if (loudnessEnhancer == null || enhancerSessionId != audioSessionId) {
                runCatching { loudnessEnhancer?.release() }
                loudnessEnhancer = LoudnessEnhancer(audioSessionId)
                enhancerSessionId = audioSessionId
            }
            val gainMb = PlaybackRuntimeState.calculateLoudnessGainMb(boostPercent)
            loudnessEnhancer?.apply {
                setTargetGain(gainMb)
                enabled = gainMb > 0
            }
        }
    }

    override fun onCreate() {
        super.onCreate()

        // Scoped per-domain cookies only (never leaks cookies across third-party domains)
        if (java.net.CookieHandler.getDefault() == null) {
            java.net.CookieHandler.setDefault(
                java.net.CookieManager(null, java.net.CookiePolicy.ACCEPT_ORIGINAL_SERVER)
            )
        }

        val httpDataSourceFactory = PooledOkHttpDataSourceFactory(StreamingHttpPool.client)
            .setDefaultRequestProperties(mapOf("Accept" to "*/*"))
        (httpDataSourceFactory as? PooledOkHttpDataSourceFactory)?.setUserAgent(
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
        )
        val baseDataSourceFactory = DefaultDataSource.Factory(this, httpDataSourceFactory)
        val dataSourceFactory = ResolvingDataSource.Factory(baseDataSourceFactory) { dataSpec ->
            val uriStr = dataSpec.uri.toString()
            if (!com.example.data.network.BulkCatalogParser.isSafeHttpUrl(uriStr)) {
                throw java.io.IOException("Blocked unsafe or local stream URI")
            }
            val headers = OfficialBroadcasterIntegration.headersForStreamUri(uriStr)
            if (headers.isEmpty()) {
                dataSpec
            } else {
                dataSpec.buildUpon()
                    .setHttpRequestHeaders(dataSpec.httpRequestHeaders + headers)
                    .build()
            }
        }

        val budget = DeviceMemoryProfile.budgetForContext(this)
        val networkTier = LivePlayerSessionManager.currentNetworkSpeedTier(this)

        val loadErrorHandlingPolicy = object : DefaultLoadErrorHandlingPolicy() {
            override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
                val httpCode = findPlaybackHttpStatusCode(loadErrorInfo.exception)
                if (httpCode != null && httpCode in PERMANENT_HTTP_ERRORS) {
                    android.util.Log.w(
                        "LivePlaybackService",
                        "Skipping retry for permanent HTTP $httpCode: ${loadErrorInfo.loadEventInfo.uri}"
                    )
                    return C.TIME_UNSET
                }
                return min((loadErrorInfo.errorCount.coerceAtLeast(1) - 1) * 700L + 500L, 2_200L)
            }

            override fun getMinimumLoadableRetryCount(dataType: Int): Int = budget.maxLoadableRetryCount
        }

        // Fast-startup live TV buffers: low first-frame threshold + memory-safe ceiling
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                budget.exoMinBufferMs,
                budget.exoMaxBufferMs,
                budget.exoBufferForPlaybackMs,
                budget.exoBufferAfterRebufferMs
            )
            .setTargetBufferBytes(budget.exoTargetBufferBytes)
            .setBackBuffer(4_000, false)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val renderersFactory = DefaultRenderersFactory(this)
            .setEnableDecoderFallback(true)

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .setUsage(C.USAGE_MEDIA)
            .build()

        val bandwidthMeter = DefaultBandwidthMeter.Builder(this)
            .setInitialBitrateEstimate(
                when (networkTier) {
                    NetworkSpeedTier.SLOW_CELLULAR -> 480_000L
                    NetworkSpeedTier.MODERATE -> 850_000L
                    NetworkSpeedTier.FAST -> 1_600_000L
                }
            )
            .build()

        // Quick ABR step-down (3s) when mobile throughput drops, steady step-up (4s) when stable
        val adaptiveTrackFactory = AdaptiveTrackSelection.Factory(
            /* minDurationForQualityIncreaseMs = */ 4_000,
            /* maxDurationForQualityDecreaseMs = */ 3_000,
            /* minDurationToRetainAfterDiscardMs = */ 6_000,
            /* bandwidthFraction = */ 0.70f
        )

        val trackSelector = DefaultTrackSelector(this, adaptiveTrackFactory).apply {
            setParameters(
                buildUponParameters()
                    .setMaxVideoSize(budget.defaultMaxVideoWidth, budget.defaultMaxVideoHeight)
                    .setForceHighestSupportedBitrate(budget.forceHighestBitrate)
                    .setAllowVideoMixedMimeTypeAdaptiveness(true)
                    .setAllowVideoNonSeamlessAdaptiveness(true)
                    .build()
            )
        }

        val initialPreference = VideoQualityPreference.AUTO

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .setBandwidthMeter(bandwidthMeter)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(dataSourceFactory)
                    .setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
                    .setLiveTargetOffsetMs(4_000)
            )
            .setLivePlaybackSpeedControl(
                DefaultLivePlaybackSpeedControl.Builder()
                    .setFallbackMinPlaybackSpeed(0.97f)
                    .setFallbackMaxPlaybackSpeed(1.04f)
                    .setTargetLiveOffsetIncrementOnRebufferMs(1_500)
                    .build()
            )
            .build()
            .apply {
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
                trackSelectionParameters = PlaybackQuality.applyQualityPreference(
                    base = trackSelectionParameters,
                    preference = initialPreference,
                    maxWidth = budget.defaultMaxVideoWidth,
                    maxHeight = budget.defaultMaxVideoHeight,
                    networkSpeedTier = networkTier
                )
                addListener(object : Player.Listener {
                    override fun onAudioSessionIdChanged(audioSessionId: Int) {
                        applyLoudnessBoost(audioSessionId, PlaybackRuntimeState.audioBoostPercent.value)
                    }
                })
                playWhenReady = true
            }

        applyLoudnessBoost(player.audioSessionId, PlaybackRuntimeState.audioBoostPercent.value)
        PlaybackRuntimeState.onAudioBoostChanged = { boost ->
            applyLoudnessBoost(player.audioSessionId, boost)
        }

        val sessionActivityIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityIntent)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (!PlaybackRuntimeState.backgroundPlayEnabled ||
            player == null ||
            !player.playWhenReady ||
            player.mediaItemCount == 0
        ) {
            stopSelf()
        }
        // When backgroundPlayEnabled is true and a live stream is playing, keep running smoothly.
    }

    override fun onDestroy() {
        PlaybackRuntimeState.onAudioBoostChanged = null
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
        enhancerSessionId = C.AUDIO_SESSION_ID_UNSET
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }
}
