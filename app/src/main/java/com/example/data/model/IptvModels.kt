package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class StreamFormat(val label: String) {
    HLS("HLS"),
    DASH("DASH"),
    MP4("MP4"),
    RTSP("RTSP"),
    YOUTUBE("YOUTUBE"),
    OTHER("OTHER");

    companion object {
        fun fromRaw(raw: String?): StreamFormat =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: HLS
    }
}

enum class PlaybackMethod(val value: String, val displayLabel: String) {
    DIRECT_HLS("DIRECT_HLS", "Direct Stream"),
    YOUTUBE_EMBED("YOUTUBE_EMBED", "YouTube Live"),
    OFFICIAL_PORTAL("OFFICIAL_PORTAL", "Official Portal");

    companion object {
        fun fromRaw(raw: String?): PlaybackMethod =
            entries.firstOrNull { it.value.equals(raw?.trim(), ignoreCase = true) } ?: DIRECT_HLS
    }
}

enum class ChannelStatus(val value: String, val label: String) {
    ACTIVE("active", "Working"),
    PENDING_STREAM("pending_stream", "Unverified"),
    BROKEN("broken", "Temporarily Unavailable"),
    AUTH_REQUIRED("auth_required", "Authorization Required"),
    INVALID_URL("invalid_url", "Invalid URL"),
    DISABLED("disabled", "Disabled");

    companion object {
        fun fromRaw(raw: String?): ChannelStatus =
            entries.firstOrNull { it.value.equals(raw, ignoreCase = true) } ?: ACTIVE
    }
}

@Keep
@IgnoreExtraProperties
data class Channel(
    @DocumentId val id: String = "",
    val name: String = "",
    val logoUrl: String = "",
    val countryCode: String = "",
    val countryName: String = "",
    val countryFlag: String = "",
    val category: String = "",
    val language: String = "",
    val networkType: String = "Public",
    val description: String = "",
    val officialWebsite: String = "",
    val streamUrl: String = "",
    val streamFormat: String = "HLS",
    val playbackMethod: String = PlaybackMethod.DIRECT_HLS.value,
    val youtubeChannelId: String = "",
    val youtubeVideoId: String = "",
    val status: String = "active",
    val healthStatus: String = "unknown",
    val healthError: String = "",
    val isPermanentError: Boolean = false,
    val lastCheckedAt: Timestamp? = null,
    val lastCheckedMs: Long = 0L,
    val lastSuccessfulPlaybackMs: Long? = null,
    val source: String = "manual",
    val nameLower: String = "",
    val duplicateKey: String = "",
    val streamVerified: Boolean = false,
    val featured: Boolean = false,
    val popular: Boolean = false,
    val trending: Boolean = false,
    val viewCount: Long = 0L,
    val accessType: String = "Free",
    val playbackType: String = "Live Stream",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    val isYouTubeEmbed: Boolean
        get() = playbackMethod.equals(PlaybackMethod.YOUTUBE_EMBED.value, ignoreCase = true) ||
            streamFormat.equals(StreamFormat.YOUTUBE.name, ignoreCase = true) ||
            streamUrl.trim().lowercase().let {
                it.contains("youtube.com/") ||
                    it.contains("youtu.be/") ||
                    it.contains("youtube-nocookie.com/")
            }

    val hasOfficialYouTubeChannel: Boolean
        get() = youtubeChannelId.isNotBlank()

    val hasYouTubeLiveVideo: Boolean
        get() = youtubeVideoId.isNotBlank()

    val isLivePlayable: Boolean
        get() = status == ChannelStatus.ACTIVE.value && (
            (isYouTubeEmbed && (youtubeVideoId.isNotBlank() || youtubeChannelId.isNotBlank())) ||
                (!isYouTubeEmbed && (streamUrl.startsWith("http://") || streamUrl.startsWith("https://")))
            )

    val isInvalidUrl: Boolean
        get() = !isLivePlayable && status != ChannelStatus.DISABLED.value &&
            (status == ChannelStatus.INVALID_URL.value || healthStatus.equals("invalid_url", ignoreCase = true))

    val isHttp404: Boolean
        get() = !isLivePlayable && !isInvalidUrl &&
            status == ChannelStatus.BROKEN.value &&
            (healthStatus.equals("http_404", ignoreCase = true) ||
                (healthStatus.equals("broken", ignoreCase = true) && healthError.contains("HTTP 404", ignoreCase = true)))

    val isHttp403: Boolean
        get() = !isLivePlayable && !isInvalidUrl &&
            (healthStatus.equals("http_403", ignoreCase = true) ||
                (status == ChannelStatus.AUTH_REQUIRED.value && healthError.contains("HTTP 403", ignoreCase = true)))

    val isAuthRequired: Boolean
        get() = !isLivePlayable && !isInvalidUrl && !isHttp403 &&
            (status == ChannelStatus.AUTH_REQUIRED.value || healthStatus.equals("auth_required", ignoreCase = true))

    val isRegionRestricted: Boolean
        get() = healthStatus.equals("region_restricted", ignoreCase = true) ||
            healthError.contains("451", ignoreCase = true) ||
            healthError.contains("geo", ignoreCase = true)

    val isPaid: Boolean
        get() = accessType.contains("Paid", ignoreCase = true) ||
            accessType.contains("Subscription", ignoreCase = true) ||
            status.equals("paid", ignoreCase = true)

    val isOffline: Boolean
        get() = healthStatus.equals("video_offline", ignoreCase = true) ||
            healthStatus.equals("vod_offline", ignoreCase = true) ||
            healthStatus.equals("offline", ignoreCase = true) ||
            healthError.contains("offline", ignoreCase = true)

    val isTempUnavailable: Boolean
        get() = !isLivePlayable && !isInvalidUrl && !isHttp404 && !isHttp403 && !isAuthRequired &&
            status == ChannelStatus.BROKEN.value

    val isUnverified: Boolean
        get() = !isLivePlayable && !isInvalidUrl && !isHttp404 && !isHttp403 && !isAuthRequired && !isTempUnavailable &&
            status != ChannelStatus.DISABLED.value

    val isVerifiedLive: Boolean
        get() = isLivePlayable && (streamVerified || healthStatus == "healthy")

    val isDirectoryOnly: Boolean
        get() = streamUrl.isBlank() && !hasOfficialYouTubeChannel && !hasYouTubeLiveVideo

    fun effectivePlaybackMethod(): PlaybackMethod = when {
        isYouTubeEmbed && (youtubeVideoId.isNotBlank() || youtubeChannelId.isNotBlank()) -> PlaybackMethod.YOUTUBE_EMBED
        playbackMethod.equals(PlaybackMethod.OFFICIAL_PORTAL.value, ignoreCase = true) || isAuthRequired -> PlaybackMethod.OFFICIAL_PORTAL
        else -> PlaybackMethod.DIRECT_HLS
    }

    fun bestYouTubeWatchUrl(): String = when {
        youtubeVideoId.isNotBlank() -> "https://www.youtube.com/watch?v=${youtubeVideoId.trim()}"
        youtubeChannelId.isNotBlank() -> "https://www.youtube.com/channel/${youtubeChannelId.trim()}/live"
        else -> ""
    }

    fun granularStatusLabel(): String = when {
        isLivePlayable && isYouTubeEmbed -> "Working (YouTube)"
        isLivePlayable -> "Working"
        isHttp404 -> "HTTP 404"
        isHttp403 -> "HTTP 403"
        isAuthRequired -> "Authorization Required"
        isInvalidUrl -> "Invalid URL"
        isTempUnavailable -> "Temporarily Unavailable"
        status == ChannelStatus.DISABLED.value -> "Disabled"
        else -> "Unverified"
    }

    fun advancedStatusLabel(): String = when {
        isLivePlayable && isYouTubeEmbed -> "OFFICIAL YOUTUBE LIVE"
        isLivePlayable && streamVerified -> "VERIFIED WORKING"
        isRegionRestricted -> "GEO RESTRICTED"
        isPaid -> "AUTHORIZATION REQUIRED"
        isAuthRequired || isHttp403 -> "AUTHORIZATION REQUIRED"
        isOffline -> "VOD / OFFLINE"
        isHttp404 || isInvalidUrl || isTempUnavailable -> "BROKEN / UNAVAILABLE"
        isYouTubeEmbed && isPermanentError -> "VOD / OFFLINE"
        isDirectoryOnly || healthStatus.equals("metadata_only", ignoreCase = true) -> "METADATA ONLY"
        status == ChannelStatus.DISABLED.value -> "DISABLED"
        else -> "PENDING VERIFICATION"
    }

    val isMetadataOnly: Boolean
        get() = isDirectoryOnly || healthStatus.equals("metadata_only", ignoreCase = true)

    val isPendingVerification: Boolean
        get() = advancedStatusLabel() == "PENDING VERIFICATION"
}

data class CatalogMetrics(
    val totalRecords: Long = 0L,
    val verifiedLiveStreams: Long = 0L,
    val unverifiedChannels: Long = 0L,
    val brokenChannels: Long = 0L,
    val authRequiredChannels: Long = 0L,
    val invalidUrlChannels: Long = 0L,
    val disabledChannels: Long = 0L,
    val freeChannels: Long = 0L,
    val paidChannels: Long = 0L,
    val directoryOnlyChannels: Long = 0L,
    val offlineChannels: Long = 0L,
    val totalCountries: Long = 0L,
    val totalCategories: Long = 0L,
    val verifiedWorkingStrictCount: Long = 0L,
    val metadataOnlyCount: Long = 0L,
    val fromServerAggregation: Boolean = false
)

data class BulkImportReport(
    val totalParsed: Int = 0,
    val imported: Int = 0,
    val updated: Int = 0,
    val skippedDuplicates: Int = 0,
    val skippedExisting: Int = 0,
    val invalidRows: Int = 0,
    val failedImports: Int = 0,
    val verifiedLiveCount: Int = 0,
    val unverifiedCount: Int = 0,
    val sampleDuplicates: List<String> = emptyList(),
    val importedIds: List<String> = emptyList(),
    val existingKeptIds: List<String> = emptyList(),
    val failedIds: List<String> = emptyList(),
    val summaryMessage: String = ""
)

data class SyncImportRecordItem(
    val id: String = "",
    val name: String = "",
    val countryCode: String = "",
    val reason: String = ""
)

data class SyncImportHistorySnapshot(
    val runId: String = "",
    val timestampMs: Long = 0L,
    val sourceLabel: String = "iptv-org Full Metadata Sync",
    val newImportedCount: Int = 0,
    val existingKeptCount: Int = 0,
    val failedImportsCount: Int = 0,
    val newImportedItems: List<SyncImportRecordItem> = emptyList(),
    val existingKeptItems: List<SyncImportRecordItem> = emptyList(),
    val failedImportItems: List<SyncImportRecordItem> = emptyList(),
    val summaryMessage: String = ""
)

enum class FullMetadataSyncStatus(val label: String) {
    IDLE("Idle"),
    DISCOVERING("Discovering Public Metadata"),
    SYNCING("Syncing to Firestore"),
    PAUSED("Paused"),
    COMPLETED("Completed"),
    PARTIAL_ERROR("Completed with Failed Batches"),
    ERROR("Error")
}

data class FullMetadataSyncState(
    val status: FullMetadataSyncStatus = FullMetadataSyncStatus.IDLE,
    val totalDiscovered: Int = 0,
    val totalImported: Int = 0,
    val newChannelsAdded: Int = 0,
    val existingChannelsSkipped: Int = 0,
    val duplicateRecords: Int = 0,
    val invalidRecords: Int = 0,
    val failedImports: Int = 0,
    val remainingRecords: Int = 0,
    val progressPercent: Int = 0,
    val countriesCovered: Int = 0,
    val bangladeshDiscovered: Int = 0,
    val indiaDiscovered: Int = 0,
    val metadataOnlyCount: Int = 0,
    val pendingStreamCount: Int = 0,
    val lastSyncTimeMs: Long? = null,
    val statusMessage: String = "Ready to discover 30,000+ worldwide channels from iptv-org metadata.",
    val lastError: String = "",
    val hasPendingResume: Boolean = false,
    val hasPendingRetry: Boolean = false
)

data class AutoSyncTelemetry(
    val source: String = "Bundled + Firestore",
    val lastSyncTimeMs: Long? = null,
    val newlyAdded: Int = 0,
    val updated: Int = 0,
    val skippedDuplicates: Int = 0,
    val failedImports: Int = 0,
    val currentDatabaseCount: Int = 0,
    val progressPercent: Int = 0,
    val status: String = "Idle",
    val lastError: String = ""
)

data class DuplicateGroup(
    val duplicateKey: String,
    val displayTitle: String,
    val countryCode: String,
    val channels: List<Channel>
)

@Keep
@IgnoreExtraProperties
data class Country(
    @DocumentId val id: String = "",
    val code: String = "",
    val name: String = "",
    val nativeName: String = "",
    val flagEmoji: String = "",
    val region: String = "",
    val popular: Boolean = false,
    val specialSection: Boolean = false,
    val status: String = "active",
    val displayOrder: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Category(
    @DocumentId val id: String = "",
    val name: String = "",
    val bengaliName: String = "",
    val iconKey: String = "tv",
    val accentHex: String = "#1E88FF",
    val status: String = "active",
    val displayOrder: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val preferredLanguage: String = "en",
    val darkMode: Boolean = true,
    val role: String = "user",
    val status: String = "active",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FavoriteChannel(
    @DocumentId val id: String = "",
    val channelId: String = "",
    val channelName: String = "",
    val logoUrl: String = "",
    val countryCode: String = "",
    val countryName: String = "",
    val category: String = "",
    val language: String = "",
    val streamUrl: String = "",
    val streamFormat: String = "HLS",
    val playbackMethod: String = PlaybackMethod.DIRECT_HLS.value,
    val youtubeChannelId: String = "",
    val youtubeVideoId: String = "",
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WatchHistoryEntry(
    @DocumentId val id: String = "",
    val channelId: String = "",
    val channelName: String = "",
    val logoUrl: String = "",
    val countryCode: String = "",
    val countryName: String = "",
    val category: String = "",
    val language: String = "",
    val streamUrl: String = "",
    val streamFormat: String = "HLS",
    val playbackMethod: String = PlaybackMethod.DIRECT_HLS.value,
    val youtubeChannelId: String = "",
    val youtubeVideoId: String = "",
    val watchCount: Long = 1L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminRecord(
    @DocumentId val id: String = "",
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val grantedBy: String = "",
    val createdAt: Timestamp? = null
)

enum class ActivityAction(val value: String, val label: String, val group: String) {
    LOGIN("LOGIN", "Signed In", "Logins"),
    WATCH_CHANNEL("WATCH_CHANNEL", "Watched Live", "Watching"),
    FAVORITE_ADD("FAVORITE_ADD", "Added Favorite", "Favorites"),
    FAVORITE_REMOVE("FAVORITE_REMOVE", "Removed Favorite", "Favorites"),
    PROFILE_UPDATE("PROFILE_UPDATE", "Updated Profile", "Profile"),
    HISTORY_CLEAR("HISTORY_CLEAR", "Cleared History", "Profile"),
    ADMIN_CHANNEL_SAVE("ADMIN_CHANNEL_SAVE", "Saved Channel", "Admin"),
    ADMIN_CHANNEL_TOGGLE("ADMIN_CHANNEL_TOGGLE", "Toggled Channel", "Admin"),
    ADMIN_CHANNEL_DELETE("ADMIN_CHANNEL_DELETE", "Deleted Channel", "Admin"),
    ADMIN_CATEGORY_SAVE("ADMIN_CATEGORY_SAVE", "Saved Category", "Admin"),
    ADMIN_CATEGORY_DELETE("ADMIN_CATEGORY_DELETE", "Deleted Category", "Admin"),
    ADMIN_COUNTRY_SAVE("ADMIN_COUNTRY_SAVE", "Saved Country", "Admin"),
    ADMIN_COUNTRY_DELETE("ADMIN_COUNTRY_DELETE", "Deleted Country", "Admin"),
    ADMIN_USER_ROLE("ADMIN_USER_ROLE", "Changed Role", "Admin"),
    ADMIN_USER_STATUS("ADMIN_USER_STATUS", "Changed Status", "Admin"),
    ADMIN_SYNC("ADMIN_SYNC", "Catalog Sync", "Admin"),
    ADMIN_HEALTH_CHECK("ADMIN_HEALTH_CHECK", "Health Check", "Admin");

    companion object {
        fun fromRaw(raw: String?): ActivityAction =
            entries.firstOrNull { it.value.equals(raw, ignoreCase = true) } ?: LOGIN
    }
}

@Keep
@IgnoreExtraProperties
data class ActivityLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val userName: String = "",
    val userRole: String = "user",
    val actionType: String = ActivityAction.LOGIN.value,
    val targetName: String = "",
    val details: String = "",
    val createdAt: Timestamp? = null
)

fun FavoriteChannel.toChannel(): Channel = Channel(
    id = channelId,
    name = channelName,
    logoUrl = logoUrl,
    countryCode = countryCode,
    countryName = countryName,
    category = category,
    language = language,
    streamUrl = streamUrl,
    streamFormat = streamFormat,
    playbackMethod = playbackMethod.ifBlank {
        if (streamFormat.equals(StreamFormat.YOUTUBE.name, ignoreCase = true) ||
            youtubeVideoId.isNotBlank() || youtubeChannelId.isNotBlank()
        ) PlaybackMethod.YOUTUBE_EMBED.value else PlaybackMethod.DIRECT_HLS.value
    },
    youtubeChannelId = youtubeChannelId,
    youtubeVideoId = youtubeVideoId,
    status = "active"
)

fun WatchHistoryEntry.toChannel(): Channel = Channel(
    id = channelId,
    name = channelName,
    logoUrl = logoUrl,
    countryCode = countryCode,
    countryName = countryName,
    category = category,
    language = language,
    streamUrl = streamUrl,
    streamFormat = streamFormat,
    playbackMethod = playbackMethod.ifBlank {
        if (streamFormat.equals(StreamFormat.YOUTUBE.name, ignoreCase = true) ||
            youtubeVideoId.isNotBlank() || youtubeChannelId.isNotBlank()
        ) PlaybackMethod.YOUTUBE_EMBED.value else PlaybackMethod.DIRECT_HLS.value
    },
    youtubeChannelId = youtubeChannelId,
    youtubeVideoId = youtubeVideoId,
    status = "active"
)

enum class EntertainmentContentType(val value: String, val label: String) {
    LIVE_TV("live_tv", "Live TV"),
    MOVIE("movie", "Movie"),
    SERIES("series", "TV Series"),
    WEB_SERIES("web_series", "Web Series"),
    CARTOON("cartoon", "Cartoon & Animation"),
    ANIME("anime", "Anime");

    companion object {
        fun fromRaw(raw: String?): EntertainmentContentType {
            val clean = raw?.trim()?.lowercase().orEmpty()
            return when {
                clean == "web_series" || clean == "webseries" -> WEB_SERIES
                clean == "series" || clean == "tv_series" || clean == "tv" -> SERIES
                clean == "cartoon" || clean == "cartoons" || clean == "animation" -> CARTOON
                clean == "anime" -> ANIME
                clean == "live_tv" || clean == "livetv" -> LIVE_TV
                else -> entries.firstOrNull { it.value.equals(clean, ignoreCase = true) } ?: MOVIE
            }
        }
    }
}

@Keep
@IgnoreExtraProperties
data class EntertainmentMediaItem(
    @DocumentId val id: String = "",
    val contentId: String = "",
    val originalTitle: String = "",
    val displayTitle: String = "",
    val titleLower: String = "",
    val contentType: String = EntertainmentContentType.MOVIE.value,
    val mediaForm: String = "standalone", // "standalone" | "episodic"
    val subCategory: String = "",
    val country: String = "",
    val language: String = "",
    val releaseYear: Int = 0,
    val genre: String = "",
    val durationMinutes: Int = 0,
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val description: String = "",
    val cast: List<String> = emptyList(),
    val director: String = "",
    val rating: Double = 0.0,
    val trailerUrl: String = "",
    val availableAudioTracks: List<String> = emptyList(),
    val availableSubtitles: List<String> = emptyList(),
    val availableResolutions: List<String> = emptyList(),
    val providerId: String = "public_open_catalog",
    val downloadAllowed: Boolean = true,
    val drmProtected: Boolean = false,
    val drmScheme: String = "",
    val seasonsCount: Int = 0,
    val episodesCount: Int = 0,
    val availabilityStatus: String = "source_missing", // "available" | "source_missing" | "temporarily_unavailable" | "not_yet_verified"
    val reviewStatus: String = "needs_review", // "approved" | "needs_review" | "draft" | "archived"
    val archived: Boolean = false,
    val duplicateKey: String = "",
    val authorizedPlaybackSource: String = "",
    val backupPlaybackSources: List<String> = emptyList(),
    val tmdbId: Long = 0L,
    val metadataSource: String = "admin_curated",
    val featured: Boolean = false,
    val popular: Boolean = false,
    val trending: Boolean = false,
    val viewCount: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MediaEpisode(
    @DocumentId val id: String = "",
    val seriesContentId: String = "",
    val seasonId: String = "",
    val seasonNumber: Int = 1,
    val episodeNumber: Int = 1,
    val episodeTitle: String = "",
    val thumbnailUrl: String = "",
    val durationMinutes: Int = 0,
    val description: String = "",
    val playbackUrl: String = "",
    val backupPlaybackSources: List<String> = emptyList(),
    val availabilityStatus: String = "source_missing",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BlockedEmailRecord(
    @DocumentId val id: String = "",
    val emailLower: String = "",
    val reason: String = "",
    val blockedBy: String = "",
    val createdAt: Timestamp? = null
)

data class BlockedAccountState(
    val isBlocked: Boolean = false,
    val email: String = "",
    val reason: String = "",
    val source: String = ""
)

data class LiveSyncSignal(
    val syncVersion: Long = 0L,
    val versionLabel: String = "",
    val message: String = "",
    val updatedBy: String = "",
    val updatedAtMs: Long = 0L
)

