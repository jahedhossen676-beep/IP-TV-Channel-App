package com.example.playback

import androidx.media3.common.C
import androidx.media3.common.TrackSelectionParameters
import com.example.settings.AppUserSettings
import com.example.settings.AspectRatioMode
import com.example.settings.BufferProfile
import com.example.settings.PlaybackEngineMode
import com.example.settings.PlayerDecoderPreference
import com.example.settings.ScreenOrientationPref
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Video quality preferences supported by the player engine.
 * Note: Actual delivered resolution always depends on the broadcaster's live stream;
 * MAX_8K removes resolution/bitrate caps up to 8K UHD (7680x4320) so the player always
 * selects the highest bitrate/resolution stream available from the channel.
 */
enum class VideoQualityPreference(val key: String, val displayLabel: String, val shortLabel: String) {
    MAX_8K("8k_max", "8K Max (Highest Available)", "8K MAX"),
    AUTO("auto", "Auto (Adaptive)", "AUTO");

    companion object {
        fun fromKey(key: String?): VideoQualityPreference =
            entries.firstOrNull { it.key == key } ?: AUTO
    }
}

object PlaybackQuality {
    const val MAX_8K_WIDTH = 7680
    const val MAX_8K_HEIGHT = 4320

    fun formatResolutionLabel(height: Int): String = when {
        height >= 4320 -> "8K (${height}p)"
        height >= 2160 -> "4K (${height}p)"
        height >= 1440 -> "2K (${height}p)"
        height >= 1080 -> "FHD (${height}p)"
        height >= 720 -> "HD (${height}p)"
        height > 0 -> "SD (${height}p)"
        else -> "Auto"
    }

    fun formatResolutionTier(width: Int, height: Int): String {
        val h = height.coerceAtLeast(0)
        val w = width.coerceAtLeast(0)
        if (h <= 0) return "Detecting..."
        val tier = when {
            h >= 4320 || w >= 7680 -> "8K UHD"
            h >= 2160 || w >= 3840 -> "4K UHD"
            h >= 1440 || w >= 2560 -> "2K QHD"
            h >= 1080 -> "FHD"
            h >= 720 -> "HD"
            else -> "SD"
        }
        return if (w > 0) "$tier ${w}x$h" else "$tier ${h}p"
    }

    fun applyQualityPreference(
        base: TrackSelectionParameters,
        preference: VideoQualityPreference,
        maxWidth: Int = MAX_8K_WIDTH,
        maxHeight: Int = MAX_8K_HEIGHT,
        networkSpeedTier: NetworkSpeedTier = NetworkSpeedTier.FAST
    ): TrackSelectionParameters {
        val adaptiveMaxBitrate = when {
            preference == VideoQualityPreference.MAX_8K -> Int.MAX_VALUE
            networkSpeedTier == NetworkSpeedTier.SLOW_CELLULAR -> 2_200_000
            networkSpeedTier == NetworkSpeedTier.MODERATE -> 6_500_000
            else -> Int.MAX_VALUE
        }
        val effectiveW = if (preference == VideoQualityPreference.MAX_8K) MAX_8K_WIDTH else maxWidth
        val effectiveH = if (preference == VideoQualityPreference.MAX_8K) MAX_8K_HEIGHT else maxHeight
        return base.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            .setMaxVideoSize(effectiveW, effectiveH)
            .setMaxVideoBitrate(adaptiveMaxBitrate)
            .setForceHighestSupportedBitrate(preference == VideoQualityPreference.MAX_8K)
            .build()
    }

    /**
     * Maps channel stream URL & metadata to the explicit Media3 MIME type when deterministic,
     * or null so DefaultMediaSourceFactory auto-sniffs progressive / raw MPEG-TS streams.
     */
    fun resolvePlaybackMimeType(streamUrl: String, streamFormat: String): String? {
        val cleanUrl = streamUrl.trim().lowercase()
        val pathOnly = cleanUrl.substringBefore('?').substringBefore('#')
        val fmt = streamFormat.trim().uppercase()

        return when {
            pathOnly.contains(".mpd") || fmt == "DASH" -> "application/dash+xml"
            pathOnly.endsWith(".mp4") || pathOnly.endsWith(".m4v") || fmt == "MP4" -> "video/mp4"
            pathOnly.endsWith(".webm") -> "video/webm"
            pathOnly.endsWith(".mkv") -> "video/x-matroska"
            fmt == "MPEG-TS" || fmt == "OTHER" || fmt == "FLV" ||
                pathOnly.contains("/rtp/") ||
                pathOnly.contains("/stream/channelid/") ||
                pathOnly.contains("/stream/service/") ||
                pathOnly.endsWith(".ts") ||
                pathOnly.endsWith(".flv") ||
                pathOnly.contains(".ism/") ||
                pathOnly.endsWith(".ism") -> null
            pathOnly.contains(".m3u8") ||
                cleanUrl.contains("format=m3u8") ||
                cleanUrl.contains("type=m3u8") ||
                cleanUrl.contains("output=hls") -> "application/x-mpegURL"
            // Extensionless URLs (redirects like jmp2.uk/stvp-*, TVHeadend, dynamic CDNs)
            // should be auto-sniffed instead of forcing HlsMediaSource.
            else -> null
        }
    }

    fun describeStreamFormatBadge(streamUrl: String, streamFormat: String): String {
        val cleanUrl = streamUrl.trim().lowercase()
        val pathOnly = cleanUrl.substringBefore('?').substringBefore('#')
        val fmt = streamFormat.trim().uppercase()
        return when {
            fmt == "YOUTUBE" || cleanUrl.contains("youtube.com/") || cleanUrl.contains("youtu.be/") -> "YouTube Live"
            pathOnly.contains(".mpd") || fmt == "DASH" -> "DASH"
            pathOnly.endsWith(".mp4") || pathOnly.endsWith(".m4v") || fmt == "MP4" -> "MP4"
            pathOnly.endsWith(".webm") -> "WEBM"
            pathOnly.endsWith(".mkv") -> "MKV"
            pathOnly.endsWith(".flv") || fmt == "FLV" -> "FLV"
            pathOnly.contains(".ism/") || pathOnly.endsWith(".ism") -> "SmoothStream"
            fmt == "MPEG-TS" || fmt == "OTHER" ||
                pathOnly.contains("/rtp/") ||
                pathOnly.contains("/stream/channelid/") ||
                pathOnly.contains("/stream/service/") ||
                pathOnly.endsWith(".ts") -> "MPEG-TS"
            pathOnly.contains(".m3u8") ||
                cleanUrl.contains("format=m3u8") ||
                cleanUrl.contains("type=m3u8") ||
                cleanUrl.contains("output=hls") -> "HLS"
            else -> "AUTO"
        }
    }

    fun classifyPlaybackErrorMessage(
        errorCode: Int,
        errorCodeName: String,
        httpStatusCode: Int?,
        isNetworkOffline: Boolean,
        isGeoRestricted: Boolean = false,
        isAuthRequired: Boolean = false,
        isEmbedDisabled: Boolean = false,
        isStreamOffline: Boolean = false
    ): String {
        if (isNetworkOffline) {
            return "ইন্টারনেট সংযোগ বিচ্ছিন্ন (Network Disconnected)। সংযোগ ফিরে এলে পুনরায় চেষ্টা করুন।"
        }
        if (isEmbedDisabled) {
            return "ইউটিউব লাইভ ব্রডকাস্টার কর্তৃক থার্ড-পার্টি অ্যাপে চালানো নিষিদ্ধ (Embed Restricted 150/152)। 'Official YouTube' বাটনে চাপ দিন।"
        }
        if (isStreamOffline) {
            return "ব্রডকাস্টটি বর্তমানে অফলাইন বা শেষ হয়ে গেছে (Stream Offline / Ended)। 'Next' বাটনে চাপ দিয়ে পরের চ্যানেল দেখুন।"
        }
        if (isGeoRestricted || httpStatusCode == 451) {
            return "এই চ্যানেলটি আপনার নির্দিষ্ট ভৌগোলিক অঞ্চলে সীমাবদ্ধ (Geo Restricted)। অননুমোদিত বাইপাস সমর্থিত নয়।"
        }
        if (isAuthRequired || httpStatusCode == 401 || httpStatusCode == 403) {
            return "এই ব্রডকাস্টটি দেখতে সাবস্ক্রিপশন বা অনুমোদন প্রয়োজন (HTTP $httpStatusCode: Authorization Required)। 'Next' চাপুন।"
        }
        if (httpStatusCode != null) {
            return when (httpStatusCode) {
                404, 410 -> "এই চ্যানেলের স্ট্রিম লিংকটি বন্ধ বা আর বিদ্যমান নেই (HTTP $httpStatusCode: Not Found)। 'Next' চাপুন।"
                429 -> "সার্ভার অতিরিক্ত ট্র্যাফিকের কারণে সাময়িক বিরতি চাইছে (HTTP 429: Rate Limited)। কিছুক্ষণ পর 'Reconnect' চাপুন।"
                in 500..599 -> "চ্যানেলের সার্ভার থেকে সাময়িক ত্রুটি এসেছে (HTTP $httpStatusCode: Server Error)। কিছুক্ষণ পর 'Reconnect' চাপুন।"
                else -> "এই স্ট্রিমটি বর্তমানে চালু করা যায়নি (HTTP $httpStatusCode)। 'Reconnect' অথবা 'Next' চাপুন।"
            }
        }
        return when (errorCode) {
            2002 -> "স্ট্রিম সার্ভারের সাথে সংযোগ টাইমআউট হয়েছে (Network Timeout)। ইন্টারনেট গতি পরীক্ষা করে 'Reconnect' চাপুন।"
            2001 -> "স্ট্রিম সার্ভারের সাথে সংযোগ স্থাপন করা যায়নি (Network Connection Failed)। 'Reconnect' চাপুন।"
            3001, 3002, 3003, 3004 -> "এই চ্যানেলের কনটেইনার বা এনকোডিং ফরম্যাট সমর্থিত নয় (Unsupported Format: $errorCodeName)।"
            4001, 4003, 4004 -> "ডিভাইসের হার্ডওয়্যার ভিডিও ডিকোডারে ত্রুটি হয়েছে (Decoder Error: $errorCodeName)।"
            else -> "লাইভ স্ট্রিম চালু করা যাচ্ছে না ($errorCodeName)। পুনরায় চেষ্টা করুন অথবা পরের চ্যানেল দেখুন।"
        }
    }

    /**
     * Clean Bengali playback message for end users without noisy internal error codes.
     * Technical codes should always be logged via Log.w/e separately.
     */
    fun formatUserFacingPlaybackErrorBn(
        errorCode: Int,
        errorCodeName: String,
        httpStatusCode: Int?,
        isNetworkOffline: Boolean,
        isGeoRestricted: Boolean = false,
        isAuthRequired: Boolean = false,
        isEmbedDisabled: Boolean = false,
        isStreamOffline: Boolean = false,
        hasYouTubeFallback: Boolean = false
    ): String = MultiSourcePlaybackManager.classifyFailure(
        httpStatusCode = httpStatusCode,
        errorCode = errorCode,
        errorCodeName = errorCodeName,
        isNetworkOffline = isNetworkOffline,
        isGeoRestricted = isGeoRestricted,
        isAuthRequired = isAuthRequired,
        isEmbedDisabled = isEmbedDisabled,
        isStreamOffline = isStreamOffline,
        hasYouTubeFallback = hasYouTubeFallback
    ).userMessageBn
}

/**
 * Lightweight process-wide state coordinating MainActivity PiP transitions,
 * LivePlaybackService background behavior, LoudnessEnhancer gain boost,
 * synchronized channel playback statuses, and LivePlayerScreen overlay state.
 */
object PlaybackRuntimeState {
    const val DEFAULT_AUDIO_BOOST_PERCENT = 135
    const val MAX_AUDIO_BOOST_PERCENT = 200

    private val _isInPipMode = MutableStateFlow(false)
    val isInPipMode: StateFlow<Boolean> = _isInPipMode.asStateFlow()

    private val _audioBoostPercent = MutableStateFlow(DEFAULT_AUDIO_BOOST_PERCENT)
    val audioBoostPercent: StateFlow<Int> = _audioBoostPercent.asStateFlow()

    private val _channelRuntimeStatuses = MutableStateFlow<Map<String, LivePlaybackStatus>>(emptyMap())
    val channelRuntimeStatuses: StateFlow<Map<String, LivePlaybackStatus>> = _channelRuntimeStatuses.asStateFlow()

    @Volatile
    var isPlayerScreenActive: Boolean = false

    @Volatile
    var isPlayingLive: Boolean = false

    @Volatile
    var isMuted: Boolean = false

    @Volatile
    var backgroundPlayEnabled: Boolean = true

    @Volatile
    var onTogglePlayPauseFromPip: (() -> Unit)? = null

    @Volatile
    var onToggleMuteFromPip: (() -> Unit)? = null

    @Volatile
    var onStateChangedForPip: (() -> Unit)? = null

    @Volatile
    var onAudioBoostChanged: ((Int) -> Unit)? = null

    fun setInPipMode(inPip: Boolean) {
        _isInPipMode.value = inPip
    }

    fun updateChannelRuntimeStatus(channelId: String, status: LivePlaybackStatus) {
        if (channelId.isBlank()) return
        val current = _channelRuntimeStatuses.value
        if (current[channelId] == status) return
        _channelRuntimeStatuses.value = current + (channelId to status)
    }

    fun runtimeStatusFor(channelId: String): LivePlaybackStatus? =
        _channelRuntimeStatuses.value[channelId]

    fun clearChannelRuntimeStatuses() {
        _channelRuntimeStatuses.value = emptyMap()
    }

    fun setAudioBoostPercent(percent: Int) {
        val clamped = percent.coerceIn(100, MAX_AUDIO_BOOST_PERCENT)
        _audioBoostPercent.value = clamped
        onAudioBoostChanged?.invoke(clamped)
    }

    /**
     * Converts 100%..200% volume boost into LoudnessEnhancer target gain in millibels (0..1500 mB).
     */
    fun calculateLoudnessGainMb(boostPercent: Int): Int =
        ((boostPercent.coerceIn(100, MAX_AUDIO_BOOST_PERCENT) - 100) * 15)

    fun notifyPipParamsChanged() {
        onStateChangedForPip?.invoke()
    }

    fun shouldAutoEnterPip(): Boolean =
        backgroundPlayEnabled && isPlayerScreenActive && isPlayingLive

    data class LivePlaybackPreferences(
        val playbackEngineMode: PlaybackEngineMode = PlaybackEngineMode.EXOPLAYER_HYBRID,
        val autoPlayEnabled: Boolean = true,
        val autoFullscreen: Boolean = false,
        val screenOrientationPref: ScreenOrientationPref = ScreenOrientationPref.AUTO_ROTATE,
        val keepScreenOn: Boolean = true,
        val decoderPreference: PlayerDecoderPreference = PlayerDecoderPreference.AUTO,
        val bufferProfile: BufferProfile = BufferProfile.BALANCED,
        val defaultAspectRatio: AspectRatioMode = AspectRatioMode.FIT,
        val subtitlesEnabled: Boolean = true,
        val preferredAudioLanguage: String = "",
        val playerGesturesEnabled: Boolean = true,
        val autoRetryPlayback: Boolean = true,
        val connectionTimeoutSeconds: Int = 10
    )

    private val _livePlaybackPrefs = MutableStateFlow(LivePlaybackPreferences())
    val livePlaybackPrefs: StateFlow<LivePlaybackPreferences> = _livePlaybackPrefs.asStateFlow()

    fun updateFromSettings(settings: AppUserSettings) {
        _livePlaybackPrefs.value = LivePlaybackPreferences(
            playbackEngineMode = settings.playbackEngineMode,
            autoPlayEnabled = settings.autoPlayEnabled,
            autoFullscreen = settings.autoFullscreen,
            screenOrientationPref = settings.screenOrientationPref,
            keepScreenOn = settings.keepScreenOn,
            decoderPreference = settings.decoderPreference,
            bufferProfile = settings.bufferProfile,
            defaultAspectRatio = settings.defaultAspectRatio,
            subtitlesEnabled = settings.subtitlesEnabled,
            preferredAudioLanguage = settings.preferredAudioLanguage,
            playerGesturesEnabled = settings.playerGesturesEnabled,
            autoRetryPlayback = settings.autoRetryPlayback,
            connectionTimeoutSeconds = settings.connectionTimeoutSeconds
        )
    }
}

data class DeviceVideoCapability(
    val maxWidth: Int,
    val maxHeight: Int,
    val displayLabel: String
)

data class VideoTrackOption(
    val label: String,
    val width: Int,
    val height: Int,
    val bitrate: Int,
    val groupIndex: Int,
    val trackIndex: Int,
    val isSelected: Boolean
)

data class AudioTrackOption(
    val id: String,
    val label: String,
    val language: String,
    val channelCount: Int,
    val groupIndex: Int,
    val trackIndex: Int,
    val isSelected: Boolean
)

data class SubtitleTrackOption(
    val id: String,
    val label: String,
    val language: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val isSelected: Boolean
)

object Media3TrackInspector {

    fun inspectDeviceVideoCapability(): DeviceVideoCapability {
        var maxW = 1920
        var maxH = 1080
        runCatching {
            val codecList = android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS)
            val videoMimes = setOf(
                "video/hevc",
                "video/avc",
                "video/x-vnd.on2.vp9",
                "video/av01"
            )
            for (info in codecList.codecInfos) {
                if (info.isEncoder) continue
                for (type in info.supportedTypes) {
                    if (type.lowercase() in videoMimes) {
                        val caps = info.getCapabilitiesForType(type)?.videoCapabilities ?: continue
                        val h = caps.supportedHeights.upper
                        val w = caps.supportedWidths.upper
                        if (h > maxH) {
                            maxH = h
                            maxW = w
                        }
                    }
                }
            }
        }
        val clampedH = maxH.coerceAtLeast(1080)
        val clampedW = maxW.coerceAtLeast(1920)
        return DeviceVideoCapability(
            maxWidth = clampedW,
            maxHeight = clampedH,
            displayLabel = PlaybackQuality.formatResolutionTier(clampedW, clampedH)
        )
    }

    fun formatResolutionTierStrict(height: Int): String = when {
        height >= 4320 -> "4320p 8K UHD"
        height >= 2160 -> "2160p 4K UHD"
        height >= 1440 -> "1440p 2K"
        height >= 1080 -> "1080p Full HD"
        height >= 720 -> "720p HD"
        height >= 480 -> "480p"
        height > 0 -> "360p"
        else -> "Auto"
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun extractVideoTrackOptions(
        tracks: androidx.media3.common.Tracks,
        maxDeviceHeight: Int = PlaybackQuality.MAX_8K_HEIGHT
    ): List<VideoTrackOption> {
        val byHeight = linkedMapOf<Int, VideoTrackOption>()
        tracks.groups.forEachIndexed { gIdx, group ->
            if (group.type != C.TRACK_TYPE_VIDEO) return@forEachIndexed
            for (tIdx in 0 until group.length) {
                if (!group.isTrackSupported(tIdx)) continue
                val format = group.getTrackFormat(tIdx)
                val h = format.height
                val w = format.width
                if (h <= 0 || h > maxDeviceHeight) continue
                val bucketH = when {
                    h >= 4320 -> 4320
                    h >= 2160 -> 2160
                    h >= 1440 -> 1440
                    h >= 1080 -> 1080
                    h >= 720 -> 720
                    h >= 480 -> 480
                    else -> 360
                }
                val existing = byHeight[bucketH]
                val selected = group.isTrackSelected(tIdx)
                if (existing == null || format.bitrate > existing.bitrate || selected) {
                    byHeight[bucketH] = VideoTrackOption(
                        label = formatResolutionTierStrict(bucketH),
                        width = w,
                        height = h,
                        bitrate = format.bitrate,
                        groupIndex = gIdx,
                        trackIndex = tIdx,
                        isSelected = selected || (existing?.isSelected == true)
                    )
                }
            }
        }
        return byHeight.values.sortedByDescending { it.height }
    }

    fun extractAudioTrackOptions(tracks: androidx.media3.common.Tracks): List<AudioTrackOption> {
        val list = mutableListOf<AudioTrackOption>()
        var trackCounter = 1
        tracks.groups.forEachIndexed { gIdx, group ->
            if (group.type != C.TRACK_TYPE_AUDIO) return@forEachIndexed
            for (tIdx in 0 until group.length) {
                if (!group.isTrackSupported(tIdx)) continue
                val fmt = group.getTrackFormat(tIdx)
                val lang = formatDisplayLanguage(fmt.language)
                val channels = if (fmt.channelCount > 0) " • ${fmt.channelCount}ch" else ""
                val label = fmt.label?.takeIf { it.isNotBlank() }
                    ?: "$lang$channels".ifBlank { "Audio Track $trackCounter" }
                list.add(
                    AudioTrackOption(
                        id = "${gIdx}_$tIdx",
                        label = label,
                        language = lang,
                        channelCount = fmt.channelCount,
                        groupIndex = gIdx,
                        trackIndex = tIdx,
                        isSelected = group.isTrackSelected(tIdx)
                    )
                )
                trackCounter++
            }
        }
        return list
    }

    fun extractSubtitleTrackOptions(tracks: androidx.media3.common.Tracks): List<SubtitleTrackOption> {
        val list = mutableListOf<SubtitleTrackOption>()
        var subCounter = 1
        tracks.groups.forEachIndexed { gIdx, group ->
            if (group.type != C.TRACK_TYPE_TEXT) return@forEachIndexed
            for (tIdx in 0 until group.length) {
                if (!group.isTrackSupported(tIdx)) continue
                val fmt = group.getTrackFormat(tIdx)
                val lang = formatDisplayLanguage(fmt.language)
                val label = fmt.label?.takeIf { it.isNotBlank() }
                    ?: lang.ifBlank { "Subtitle Track $subCounter" }
                list.add(
                    SubtitleTrackOption(
                        id = "${gIdx}_$tIdx",
                        label = label,
                        language = lang,
                        groupIndex = gIdx,
                        trackIndex = tIdx,
                        isSelected = group.isTrackSelected(tIdx)
                    )
                )
                subCounter++
            }
        }
        return list
    }

    fun applyVideoTrackOverride(
        player: androidx.media3.common.Player,
        tracks: androidx.media3.common.Tracks,
        option: VideoTrackOption?,
        maxDeviceCap: DeviceVideoCapability
    ) {
        val builder = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        if (option == null) {
            builder
                .setMaxVideoSize(maxDeviceCap.maxWidth, maxDeviceCap.maxHeight)
                .setMaxVideoBitrate(Int.MAX_VALUE)
        } else {
            val group = tracks.groups.getOrNull(option.groupIndex)
            if (group != null && option.trackIndex in 0 until group.length) {
                builder.addOverride(
                    androidx.media3.common.TrackSelectionOverride(
                        group.mediaTrackGroup,
                        listOf(option.trackIndex)
                    )
                )
            } else {
                builder.setMaxVideoSize(option.width.coerceAtLeast(640), option.height)
            }
        }
        player.trackSelectionParameters = builder.build()
    }

    fun applyAudioTrackOverride(
        player: androidx.media3.common.Player,
        tracks: androidx.media3.common.Tracks,
        option: AudioTrackOption
    ) {
        val group = tracks.groups.getOrNull(option.groupIndex) ?: return
        if (option.trackIndex !in 0 until group.length) return
        val params = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            .addOverride(
                androidx.media3.common.TrackSelectionOverride(
                    group.mediaTrackGroup,
                    listOf(option.trackIndex)
                )
            )
            .build()
        player.trackSelectionParameters = params
    }

    fun applySubtitleTrackOverride(
        player: androidx.media3.common.Player,
        tracks: androidx.media3.common.Tracks,
        option: SubtitleTrackOption?
    ) {
        val builder = player.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
        if (option == null) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            val group = tracks.groups.getOrNull(option.groupIndex)
            if (group != null && option.trackIndex in 0 until group.length) {
                builder.addOverride(
                    androidx.media3.common.TrackSelectionOverride(
                        group.mediaTrackGroup,
                        listOf(option.trackIndex)
                    )
                )
            }
        }
        player.trackSelectionParameters = builder.build()
    }

    private fun formatDisplayLanguage(raw: String?): String {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty() || clean.equals("und", ignoreCase = true)) return "Default"
        return java.util.Locale.forLanguageTag(clean).displayLanguage.ifBlank { clean.uppercase() }
    }
}

