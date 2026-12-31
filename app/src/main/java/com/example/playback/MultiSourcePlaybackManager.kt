package com.example.playback

import com.example.data.model.Channel
import com.example.data.network.BulkCatalogParser

/**
 * Truthful runtime playback status shared across LivePlayerScreen,
 * Channel Information Card, and ChannelCard lists so statuses never conflict.
 * Never marks a channel as [PLAYING] based solely on HTTP 200 or static metadata.
 */
enum class LivePlaybackStatus(
    val labelEn: String,
    val labelBn: String
) {
    PLAYING("Playing", "চলছে"),
    CONNECTING("Connecting", "সংযোগ হচ্ছে"),
    BUFFERING("Buffering", "বাফার হচ্ছে"),
    OFFLINE("Offline", "অফলাইন"),
    STREAM_ERROR("Stream Error", "স্ট্রিমে সমস্যা"),
    YOUTUBE_AVAILABLE("YouTube Available", "YouTube উপলব্ধ")
}

/**
 * Authorized multi-source playback priority order:
 * 1. Verified Official Live Stream
 * 2. Official HLS Stream
 * 3. Official YouTube Live Embed
 * 4. Broadcaster's Authorized Website / Official Portal
 * 5. Authorized Backup Source (deep-segment verified backup HLS)
 */
enum class PlaybackSourceKind(val priority: Int, val labelEn: String, val labelBn: String) {
    VERIFIED_OFFICIAL_LIVE(1, "Verified Official Live", "যাচাইকৃত অফিসিয়াল লাইভ"),
    OFFICIAL_HLS(2, "Official HLS Stream", "অফিসিয়াল HLS স্ট্রিম"),
    OFFICIAL_YOUTUBE_EMBED(3, "Official YouTube Live", "অফিসিয়াল YouTube লাইভ"),
    OFFICIAL_PORTAL(4, "Official Portal", "অফিসিয়াল পোর্টাল"),
    AUTHORIZED_BACKUP_SOURCE(5, "Authorized Backup Source", "অনুমোদিত ব্যাকআপ সোর্স")
}

data class PlaybackCandidate(
    val kind: PlaybackSourceKind,
    val url: String = "",
    val streamFormat: String = "HLS",
    val youtubeChannelId: String = "",
    val youtubeVideoId: String = "",
    val label: String = kind.labelEn,
    val isAuthorizedOverride: Boolean = false
) {
    val isInAppPlayable: Boolean
        get() = kind != PlaybackSourceKind.OFFICIAL_PORTAL

    val isYouTube: Boolean
        get() = kind == PlaybackSourceKind.OFFICIAL_YOUTUBE_EMBED
}

data class StreamFailureClassification(
    val runtimeStatus: LivePlaybackStatus,
    val userTitleBn: String,
    val userMessageBn: String,
    val developerDetail: String,
    val isPermanent: Boolean,
    val shouldTryNextSource: Boolean
)

/**
 * Orchestrates authorized multi-source fallback without DRM/token/restriction bypasses.
 */
object MultiSourcePlaybackManager {

    private val SAFE_YT_VIDEO_REGEX = Regex("^[a-zA-Z0-9_-]{11}$")
    private val SAFE_YT_CHANNEL_REGEX = Regex("^UC[a-zA-Z0-9_-]{20,26}$")

    fun buildSourceChain(
        channel: Channel,
        overrideConfig: AuthorizedStreamConfig? = null,
        officialSpec: OfficialBroadcasterSpec? = null,
        includeBrokenDirectHls: Boolean = false
    ): List<PlaybackCandidate> {
        val candidates = mutableListOf<PlaybackCandidate>()

        fun addUnique(candidate: PlaybackCandidate) {
            val duplicate = candidates.any { existing ->
                existing.kind == candidate.kind &&
                    existing.url == candidate.url &&
                    existing.youtubeChannelId == candidate.youtubeChannelId &&
                    existing.youtubeVideoId == candidate.youtubeVideoId
            }
            if (!duplicate) candidates.add(candidate)
        }

        // Priority 1: Authorized / session-bound official live stream override
        val overrideUrl = overrideConfig?.streamUrl?.trim().orEmpty()
        if (overrideUrl.isNotEmpty() && BulkCatalogParser.isSafeHttpUrl(overrideUrl)) {
            addUnique(
                PlaybackCandidate(
                    kind = PlaybackSourceKind.VERIFIED_OFFICIAL_LIVE,
                    url = overrideUrl,
                    streamFormat = PlaybackQuality.describeStreamFormatBadge(overrideUrl, channel.streamFormat),
                    label = "Verified Official Stream",
                    isAuthorizedOverride = true
                )
            )
        }

        // Priority 1 / 2: Channel's direct HLS / DASH stream (skip YouTube watch URLs & dead 404s unless forced)
        val rawUrl = channel.streamUrl.trim()
        val isRawSafeHttp = rawUrl.isNotEmpty() && BulkCatalogParser.isSafeHttpUrl(rawUrl)
        val isYouTubeUrl = rawUrl.contains("youtube.com/", ignoreCase = true) ||
            rawUrl.contains("youtu.be/", ignoreCase = true)
        val directIsHealthy = !channel.isHttp404 && !channel.isInvalidUrl && !channel.isAuthRequired &&
            !channel.isHttp403 && !channel.isPaid && !channel.isRegionRestricted

        if (isRawSafeHttp && !isYouTubeUrl && ((channel.isLivePlayable && directIsHealthy) || includeBrokenDirectHls)) {
            val kind = if (channel.streamVerified && channel.isLivePlayable && directIsHealthy) {
                PlaybackSourceKind.VERIFIED_OFFICIAL_LIVE
            } else {
                PlaybackSourceKind.OFFICIAL_HLS
            }
            addUnique(
                PlaybackCandidate(
                    kind = kind,
                    url = rawUrl,
                    streamFormat = PlaybackQuality.describeStreamFormatBadge(rawUrl, channel.streamFormat),
                    label = kind.labelEn
                )
            )
        }

        // Priority 3: Official YouTube Live Embed (valid videoId or channelId)
        val cleanVid = channel.youtubeVideoId.trim().takeIf { SAFE_YT_VIDEO_REGEX.matches(it) }.orEmpty()
        val cleanCid = channel.youtubeChannelId.trim().takeIf { SAFE_YT_CHANNEL_REGEX.matches(it) }.orEmpty()
        if (cleanVid.isNotEmpty() || cleanCid.isNotEmpty()) {
            val watchUrl = if (cleanVid.isNotEmpty()) {
                "https://www.youtube.com/watch?v=$cleanVid"
            } else {
                "https://www.youtube.com/channel/$cleanCid/live"
            }
            addUnique(
                PlaybackCandidate(
                    kind = PlaybackSourceKind.OFFICIAL_YOUTUBE_EMBED,
                    url = watchUrl,
                    streamFormat = "YOUTUBE",
                    youtubeChannelId = cleanCid,
                    youtubeVideoId = cleanVid,
                    label = "Official YouTube Live"
                )
            )
        }

        // Priority 4: Broadcaster's authorized website / official portal
        val portalUrl = officialSpec?.portalUrl?.trim()
            ?.takeIf { BulkCatalogParser.isSafeHttpUrl(it) }
            ?: channel.officialWebsite.trim().takeIf { BulkCatalogParser.isSafeHttpUrl(it) }
            ?: ""
        if (portalUrl.isNotEmpty()) {
            addUnique(
                PlaybackCandidate(
                    kind = PlaybackSourceKind.OFFICIAL_PORTAL,
                    url = portalUrl,
                    streamFormat = "PORTAL",
                    label = "Official Portal"
                )
            )
        }

        // Priority 5: Authorized Backup Source (deep-segment verified alternate HLS feed)
        val backupUrl = OfficialBroadcasterIntegration.backupStreamUrlFor(channel.id)
        if (!backupUrl.isNullOrEmpty() && !backupUrl.equals(rawUrl, ignoreCase = true) && !backupUrl.equals(overrideUrl, ignoreCase = true)) {
            addUnique(
                PlaybackCandidate(
                    kind = PlaybackSourceKind.AUTHORIZED_BACKUP_SOURCE,
                    url = backupUrl,
                    streamFormat = PlaybackQuality.describeStreamFormatBadge(backupUrl, channel.streamFormat),
                    label = PlaybackSourceKind.AUTHORIZED_BACKUP_SOURCE.labelEn
                )
            )
        }

        return candidates.sortedBy { it.kind.priority }
    }

    /**
     * Returns the index of the next authorized in-app playable source after [currentIndex],
     * or null when no further in-app source remains.
     */
    fun nextInAppCandidateIndex(chain: List<PlaybackCandidate>, currentIndex: Int): Int? {
        for (i in (currentIndex + 1) until chain.size) {
            if (chain[i].isInAppPlayable) return i
        }
        return null
    }

    /**
     * Returns the first official portal fallback candidate if present in [chain].
     */
    fun findPortalCandidate(chain: List<PlaybackCandidate>): PlaybackCandidate? =
        chain.firstOrNull { it.kind == PlaybackSourceKind.OFFICIAL_PORTAL }

    /**
     * Returns the first official YouTube candidate if present in [chain].
     */
    fun findYouTubeCandidate(chain: List<PlaybackCandidate>): PlaybackCandidate? =
        chain.firstOrNull { it.kind == PlaybackSourceKind.OFFICIAL_YOUTUBE_EMBED }

    /**
     * Returns the verified authorized backup HLS candidate if present in [chain].
     */
    fun findBackupCandidate(chain: List<PlaybackCandidate>): PlaybackCandidate? =
        chain.firstOrNull { it.kind == PlaybackSourceKind.AUTHORIZED_BACKUP_SOURCE }

    /**
     * Classifies a runtime playback error into clean user-facing Bengali copy
     * plus technical developer details strictly for Logcat diagnostics.
     */
    fun classifyFailure(
        httpStatusCode: Int?,
        errorCode: Int,
        errorCodeName: String = "",
        isNetworkOffline: Boolean = false,
        isGeoRestricted: Boolean = false,
        isAuthRequired: Boolean = false,
        isEmbedDisabled: Boolean = false,
        isStreamOffline: Boolean = false,
        hasYouTubeFallback: Boolean = false
    ): StreamFailureClassification {
        val devDetail = buildString {
            append("code=").append(errorCode)
            if (errorCodeName.isNotBlank()) append(" (").append(errorCodeName).append(")")
            if (httpStatusCode != null) append(" http=").append(httpStatusCode)
            if (isNetworkOffline) append(" offline=true")
            if (isGeoRestricted) append(" geo=true")
            if (isAuthRequired) append(" auth=true")
            if (isEmbedDisabled) append(" embedDisabled=true")
            if (isStreamOffline) append(" streamOffline=true")
        }

        return when {
            isNetworkOffline -> StreamFailureClassification(
                runtimeStatus = LivePlaybackStatus.OFFLINE,
                userTitleBn = "ইন্টারনেট সংযোগ বিচ্ছিন্ন",
                userMessageBn = "আপনার ইন্টারনেট সংযোগ পাওয়া যাচ্ছে না। সংযোগ ফিরে এলে পুনরায় চেষ্টা করুন।",
                developerDetail = devDetail,
                isPermanent = false,
                shouldTryNextSource = false
            )
            isEmbedDisabled -> StreamFailureClassification(
                runtimeStatus = if (hasYouTubeFallback) LivePlaybackStatus.YOUTUBE_AVAILABLE else LivePlaybackStatus.STREAM_ERROR,
                userTitleBn = "অফিসিয়াল YouTube-এ দেখুন",
                userMessageBn = "এই চ্যানেলটি অ্যাপের ভেতরে সরাসরি চালানো যায় না। নিচের বাটন থেকে অফিসিয়াল YouTube-এ দেখতে পারবেন।",
                developerDetail = devDetail,
                isPermanent = true,
                shouldTryNextSource = false
            )
            isStreamOffline -> StreamFailureClassification(
                runtimeStatus = LivePlaybackStatus.OFFLINE,
                userTitleBn = "সম্প্রচার এখন অফলাইন",
                userMessageBn = "এই চ্যানেলের লাইভ সম্প্রচার বর্তমানে বন্ধ রয়েছে। কিছুক্ষণ পর আবার চেষ্টা করুন বা পরের চ্যানেল দেখুন।",
                developerDetail = devDetail,
                isPermanent = false,
                shouldTryNextSource = true
            )
            isGeoRestricted || httpStatusCode == 451 -> StreamFailureClassification(
                runtimeStatus = LivePlaybackStatus.STREAM_ERROR,
                userTitleBn = "অঞ্চলগত সীমাবদ্ধতা",
                userMessageBn = "এই চ্যানেলটি আপনার বর্তমান অঞ্চলে সম্প্রচারিত হচ্ছে না (Geo Restricted)। অফিসিয়াল পোর্টাল বা অন্য নেটওয়ার্কে চেষ্টা করুন।",
                developerDetail = devDetail,
                isPermanent = false,
                shouldTryNextSource = true
            )
            isAuthRequired || httpStatusCode == 401 || httpStatusCode == 403 -> StreamFailureClassification(
                runtimeStatus = LivePlaybackStatus.STREAM_ERROR,
                userTitleBn = "অনুমোদিত অ্যাক্সেস প্রয়োজন",
                userMessageBn = "এই চ্যানেলটি দেখতে ব্রডকাস্টারের অফিসিয়াল পোর্টাল বা অনুমোদিত সেশন লিংক প্রয়োজন।",
                developerDetail = devDetail,
                isPermanent = true,
                shouldTryNextSource = true
            )
            httpStatusCode == 404 || httpStatusCode == 410 -> StreamFailureClassification(
                runtimeStatus = LivePlaybackStatus.OFFLINE,
                userTitleBn = "স্ট্রিম এখন উপলব্ধ নয়",
                userMessageBn = "এই চ্যানেলের সরাসরি সম্প্রচার লিংকটি বর্তমানে পাওয়া যাচ্ছে না। অফিসিয়াল YouTube বা পোর্টাল ব্যবহার করুন।",
                developerDetail = devDetail,
                isPermanent = true,
                shouldTryNextSource = true
            )
            httpStatusCode == 429 || (httpStatusCode != null && httpStatusCode in 500..599) -> StreamFailureClassification(
                runtimeStatus = LivePlaybackStatus.STREAM_ERROR,
                userTitleBn = "সার্ভারে সাময়িক সমস্যা",
                userMessageBn = "চ্যানেলের সার্ভার থেকে এখন রেসপন্স পাওয়া যাচ্ছে না। কিছুক্ষণ পর আবার চেষ্টা করুন।",
                developerDetail = devDetail,
                isPermanent = false,
                shouldTryNextSource = true
            )
            errorCode == 2002 || errorCode == 2001 -> StreamFailureClassification(
                runtimeStatus = LivePlaybackStatus.OFFLINE,
                userTitleBn = "সংযোগে সমস্যা হয়েছে",
                userMessageBn = "চ্যানেল সার্ভারের সাথে সংযোগ স্থাপন করা যায়নি। নেটওয়ার্ক যাচাই করে আবার চেষ্টা করুন।",
                developerDetail = devDetail,
                isPermanent = false,
                shouldTryNextSource = true
            )
            errorCode in setOf(3001, 3002, 3003, 3004, 4001, 4003, 4004) -> StreamFailureClassification(
                runtimeStatus = LivePlaybackStatus.STREAM_ERROR,
                userTitleBn = "ভিডিও চালু করা যায়নি",
                userMessageBn = "এই চ্যানেলের ভিডিও ফরম্যাটটি এই ডিভাইসে সমর্থিত নয়। অন্য সোর্স বা পরের চ্যানেল চেষ্টা করুন।",
                developerDetail = devDetail,
                isPermanent = false,
                shouldTryNextSource = true
            )
            else -> StreamFailureClassification(
                runtimeStatus = LivePlaybackStatus.STREAM_ERROR,
                userTitleBn = "লাইভ স্ট্রিমে সমস্যা",
                userMessageBn = "চ্যানেলটি এখন চালু করা যায়নি। পুনরায় চেষ্টা করুন অথবা অন্য চ্যানেল দেখুন।",
                developerDetail = devDetail,
                isPermanent = false,
                shouldTryNextSource = true
            )
        }
    }

    /**
     * Resolves the truthful badge status for a channel card or info header,
     * preferring live runtime playback state whenever observed in the current session.
     */
    fun resolveDisplayStatus(
        channel: Channel,
        observedStatus: LivePlaybackStatus?
    ): LivePlaybackStatus? {
        if (observedStatus != null) return observedStatus
        return when {
            channel.isLivePlayable && channel.isYouTubeEmbed -> LivePlaybackStatus.YOUTUBE_AVAILABLE
            channel.isHttp404 || channel.isTempUnavailable || channel.isOffline -> LivePlaybackStatus.OFFLINE
            channel.isInvalidUrl -> LivePlaybackStatus.STREAM_ERROR
            channel.hasOfficialYouTubeChannel && !channel.isLivePlayable -> LivePlaybackStatus.YOUTUBE_AVAILABLE
            else -> null
        }
    }
}
