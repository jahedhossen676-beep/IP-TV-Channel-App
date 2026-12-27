package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

/**
 * Smart content availability states — strictly derived from actual metadata & stream URL presence.
 */
enum class ContentAvailabilityStatus(val value: String, val label: String) {
    AVAILABLE("available", "Available to Play"),
    SOURCE_MISSING("source_missing", "Source Missing"),
    TEMPORARILY_UNAVAILABLE("temporarily_unavailable", "Temporarily Unavailable"),
    NOT_YET_VERIFIED("not_yet_verified", "Not Yet Verified");

    val isPlayable: Boolean get() = this == AVAILABLE

    companion object {
        fun fromRaw(raw: String?): ContentAvailabilityStatus =
            entries.firstOrNull { it.value.equals(raw?.trim(), ignoreCase = true) } ?: NOT_YET_VERIFIED
    }
}

enum class VodPlaybackMode(val value: String, val label: String) {
    FULL("full", "Full Video"),
    TRAILER("trailer", "Official Trailer");

    companion object {
        fun fromRaw(raw: String?): VodPlaybackMode =
            entries.firstOrNull { it.value.equals(raw?.trim(), ignoreCase = true) } ?: FULL
    }
}

enum class MediaSourceFormat(val value: String, val label: String) {
    HLS("HLS", "HLS (.m3u8)"),
    DASH("DASH", "DASH (.mpd)"),
    MP4("MP4", "MP4 / Direct"),
    YOUTUBE("YOUTUBE", "YouTube Trailer"),
    OTHER("OTHER", "HTTP Stream")
}

@Keep
@IgnoreExtraProperties
data class MediaPlaybackSource(
    val url: String = "",
    val label: String = "Primary Source",
    val format: String = MediaSourceFormat.OTHER.value,
    val isPrimary: Boolean = true,
    val isAuthorized: Boolean = true,
    val status: String = ContentAvailabilityStatus.NOT_YET_VERIFIED.value
)

data class PlaybackSourceVerificationResult(
    val url: String,
    val isReachable: Boolean,
    val isValidVideoSource: Boolean,
    val httpCode: Int? = null,
    val detectedFormat: MediaSourceFormat = MediaSourceFormat.OTHER,
    val contentType: String = "",
    val message: String = ""
)

enum class MediaReviewStatus(val value: String, val label: String) {
    APPROVED("approved", "Approved"),
    NEEDS_REVIEW("needs_review", "Needs Review"),
    DRAFT("draft", "Draft"),
    ARCHIVED("archived", "Archived");

    companion object {
        fun fromRaw(raw: String?): MediaReviewStatus =
            entries.firstOrNull { it.value.equals(raw?.trim(), ignoreCase = true) } ?: NEEDS_REVIEW
    }
}

enum class MediaSortOption(val value: String, val label: String) {
    TITLE_ASC("title_asc", "Title (A–Z)"),
    NEWEST("newest", "Recently Added"),
    POPULAR("popular", "Most Popular"),
    TOP_RATED("top_rated", "Top Rated"),
    YEAR_DESC("year_desc", "Release Year");

    companion object {
        fun fromRaw(raw: String?): MediaSortOption =
            entries.firstOrNull { it.value.equals(raw?.trim(), ignoreCase = true) } ?: TITLE_ASC
    }
}

object MovieCategories {
    val all = listOf(
        "Action", "Adventure", "Comedy", "Drama", "Horror", "Romance",
        "Thriller", "Science Fiction", "Fantasy", "Mystery", "Documentary",
        "Animation", "Crime", "Family", "History"
    )
}

object CartoonCategories {
    val all = listOf(
        "Animated Movies", "Cartoon Series", "Kids Animation",
        "Anime Movies", "Anime Series", "Popular Animation",
        "Trending Animation", "Trending Cartoons"
    )
}

object WebSeriesCategories {
    val all = listOf(
        "Trending Web Series", "Popular Web Series", "Top Rated",
        "Korean Web Series", "Turkish Web Series", "Indian Web Series",
        "International Web Series", "Drama Series", "Action Series", "Comedy Series"
    )
}

object TvSeriesCategories {
    val all = listOf(
        "Popular TV Shows", "Trending TV Shows", "Top Rated Series",
        "Latest Series", "Drama Series", "Action Series", "Comedy Series"
    )
}

object TvGenres {
    val all = listOf(
        "Action & Adventure", "Animation", "Comedy", "Crime", "Documentary",
        "Drama", "Family", "Kids", "Mystery", "Sci-Fi & Fantasy", "Soap"
    )
}

object CartoonSubCategories {
    val all = listOf(
        "Kids",
        "Classic Cartoon",
        "Modern Animation",
        "Educational Animation",
        "International Animation",
        "Cartoon Movies",
        "Cartoon Series"
    )
}

object AnimeSubCategories {
    val all = listOf(
        "Action",
        "Adventure",
        "Fantasy",
        "Romance",
        "Comedy",
        "Mystery",
        "Sci-Fi",
        "Drama"
    )

    val audioLanguages = listOf(
        "Japanese",
        "English",
        "Hindi",
        "Bengali"
    )
}

object MovieSubCategories {
    val all = listOf(
        "Hollywood",
        "Bollywood",
        "Bengali",
        "Bangladesh",
        "Indian Bengali",
        "South Indian",
        "Tamil",
        "Telugu",
        "Malayalam",
        "Hindi Dubbed",
        "Bengali Dubbed",
        "Korean",
        "Chinese",
        "Japanese",
        "Turkish",
        "Documentary",
        "International"
    )
}

object SeriesSubCategories {
    val all = listOf(
        "Web Series",
        "Korean Drama",
        "Turkish Drama",
        "Bengali Series",
        "Hindi Web Series",
        "Chinese Drama",
        "Japanese Drama",
        "Pakistani Drama",
        "Documentary Series"
    )
}

object SupportedEntertainmentLanguages {
    val all = listOf(
        "Bengali", "Hindi", "English", "Tamil", "Telugu", "Malayalam",
        "Kannada", "Korean", "Chinese", "Japanese", "Turkish", "Arabic", "Urdu"
    )
}

@Keep
@IgnoreExtraProperties
data class MediaSeason(
    @DocumentId val id: String = "",
    val seriesContentId: String = "",
    val seasonNumber: Int = 1,
    val title: String = "",
    val description: String = "",
    val posterUrl: String = "",
    val episodeCount: Int = 0,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MediaWatchlistItem(
    @DocumentId val id: String = "",
    val mediaId: String = "",
    val contentType: String = EntertainmentContentType.MOVIE.value,
    val title: String = "",
    val posterUrl: String = "",
    val country: String = "",
    val language: String = "",
    val genre: String = "",
    val releaseYear: Int = 0,
    val availabilityStatus: String = ContentAvailabilityStatus.NOT_YET_VERIFIED.value,
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MediaPlaybackProgress(
    @DocumentId val id: String = "",
    val progressId: String = "",
    val mediaId: String = "",
    val contentType: String = EntertainmentContentType.MOVIE.value,
    val episodeId: String = "",
    val seasonNumber: Int = 0,
    val episodeNumber: Int = 0,
    val title: String = "",
    val episodeTitle: String = "",
    val posterUrl: String = "",
    val playbackUrl: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val completed: Boolean = false,
    val updatedAt: Timestamp? = null
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

@Keep
@IgnoreExtraProperties
data class RecentlyViewedMedia(
    @DocumentId val id: String = "",
    val mediaId: String = "",
    val contentType: String = EntertainmentContentType.MOVIE.value,
    val title: String = "",
    val posterUrl: String = "",
    val country: String = "",
    val language: String = "",
    val genre: String = "",
    val releaseYear: Int = 0,
    val viewedAt: Timestamp? = null
)

data class MediaFilter(
    val searchQuery: String = "",
    val country: String = "ALL",
    val language: String = "ALL",
    val genre: String = "ALL",
    val subCategory: String = "ALL",
    val releaseYear: Int = 0, // 0 = All years
    val minRating: Double = 0.0,
    val availability: String = "ALL",
    val mediaForm: String = "ALL", // "ALL" | "standalone" | "episodic"
    val sortOption: MediaSortOption = MediaSortOption.TITLE_ASC,
    val includeArchived: Boolean = false,
    val playableOnly: Boolean = false
)

data class AdjacentEpisodes(
    val previous: MediaEpisode? = null,
    val next: MediaEpisode? = null
)

data class ContentQualityIssue(
    val code: String,
    val label: String
)

data class ContentQualitySummary(
    val totalItems: Int = 0,
    val missingPoster: Int = 0,
    val missingDescription: Int = 0,
    val missingReleaseYear: Int = 0,
    val missingSource: Int = 0,
    val missingRating: Int = 0,
    val missingTrailer: Int = 0,
    val needsReview: Int = 0,
    val duplicateGroups: Int = 0
)

data class MediaCategoryAuditSummary(
    val contentType: String = "",
    val totalItems: Int = 0,
    val playableItems: Int = 0,
    val sourceMissingItems: Int = 0,
    val missingMetadataItems: Int = 0,
    val duplicateGroups: Int = 0,
    val seasonsCount: Int = 0,
    val episodesCount: Int = 0
)

data class GlobalContentAuditReport(
    val generatedAtMs: Long = 0L,
    val totalLiveChannels: Int = 0,
    val liveCountryCount: Int = 0,
    val livePlayableChannels: Int = 0,
    val liveVerifiedChannels: Int = 0,
    val liveAuthRequiredChannels: Int = 0,
    val liveBrokenOrOfflineChannels: Int = 0,
    val liveInvalidUrlChannels: Int = 0,
    val liveNotTestedChannels: Int = 0,
    val liveDuplicateGroups: Int = 0,
    val bdTotalChannels: Int = 0,
    val bdLivePlayableChannels: Int = 0,
    val bdAuthRequiredChannels: Int = 0,
    val bdBrokenOrOfflineChannels: Int = 0,
    val moviesAudit: MediaCategoryAuditSummary = MediaCategoryAuditSummary(contentType = "movie"),
    val seriesAudit: MediaCategoryAuditSummary = MediaCategoryAuditSummary(contentType = "series"),
    val webSeriesAudit: MediaCategoryAuditSummary = MediaCategoryAuditSummary(contentType = "web_series"),
    val cartoonsAudit: MediaCategoryAuditSummary = MediaCategoryAuditSummary(contentType = "cartoon"),
    val animeAudit: MediaCategoryAuditSummary = MediaCategoryAuditSummary(contentType = "anime"),
    val totalMediaItems: Int = 0,
    val totalPlayableMedia: Int = 0,
    val totalMediaDuplicates: Int = 0,
    val totalMissingMetadata: Int = 0,
    val totalMissingSources: Int = 0,
    val episodeThumbnailsMissing: Int = 0,
    val tmdbConfigured: Boolean = false
)

data class MediaDeleteDependencyReport(
    val mediaId: String,
    val title: String,
    val seasonsCount: Int = 0,
    val episodesCount: Int = 0,
    val inCurrentWatchlist: Boolean = false,
    val hasPlaybackProgress: Boolean = false
) {
    val hasDependencies: Boolean
        get() = seasonsCount > 0 || episodesCount > 0 || inCurrentWatchlist || hasPlaybackProgress
}

object EntertainmentDomainHelpers {

    const val PROVIDER_INTERNET_ARCHIVE = "internet_archive_public"

    fun isResolvablePublicArchiveItem(item: EntertainmentMediaItem): Boolean =
        item.id.startsWith("ia_") &&
            item.providerId.equals(PROVIDER_INTERNET_ARCHIVE, ignoreCase = true) &&
            !item.archived

    fun isSafePlaybackUrl(url: String?): Boolean {
        val clean = url?.trim().orEmpty()
        return clean.startsWith("https://", ignoreCase = true) || clean.startsWith("http://", ignoreCase = true)
    }

    private val YOUTUBE_ID_REGEX = Regex("^[a-zA-Z0-9_-]{11}$")

    fun extractYouTubeVideoId(url: String?): String? {
        val clean = url?.trim().orEmpty()
        if (clean.isEmpty() || !isSafePlaybackUrl(clean)) return null
        val lower = clean.lowercase()
        if (!lower.contains("youtube.com") && !lower.contains("youtu.be") && !lower.contains("youtube-nocookie.com")) {
            return null
        }
        val queryMatch = Regex("[?&]v=([a-zA-Z0-9_-]{11})").find(clean)?.groupValues?.getOrNull(1)
        if (queryMatch != null && YOUTUBE_ID_REGEX.matches(queryMatch)) return queryMatch

        val pathMatch = Regex("(?:youtu\\.be/|/embed/|/shorts/|/live/)([a-zA-Z0-9_-]{11})").find(clean)?.groupValues?.getOrNull(1)
        if (pathMatch != null && YOUTUBE_ID_REGEX.matches(pathMatch)) return pathMatch

        return null
    }

    fun detectSourceFormat(url: String?): MediaSourceFormat {
        val clean = url?.trim().orEmpty()
        if (clean.isEmpty()) return MediaSourceFormat.OTHER
        if (extractYouTubeVideoId(clean) != null) return MediaSourceFormat.YOUTUBE
        val lower = clean.lowercase().substringBefore('?')
        return when {
            lower.endsWith(".m3u8") || lower.contains(".m3u8") || lower.contains("/hls/") -> MediaSourceFormat.HLS
            lower.endsWith(".mpd") || lower.contains(".mpd") || lower.contains("/dash/") -> MediaSourceFormat.DASH
            lower.endsWith(".mp4") || lower.endsWith(".mov") || lower.endsWith(".mkv") || lower.endsWith(".webm") || lower.endsWith(".m4v") ->
                MediaSourceFormat.MP4
            else -> MediaSourceFormat.OTHER
        }
    }

    /**
     * Resolves all authorized full-movie/full-episode playback sources (Primary + Backup URLs).
     * Strictly NEVER includes trailerUrl — trailers must stay isolated from full playback sources.
     */
    fun resolveMediaFullSources(item: EntertainmentMediaItem): List<MediaPlaybackSource> {
        val status = computeAvailability(item).value
        val urls = buildList {
            val primary = item.authorizedPlaybackSource.trim()
            if (isSafePlaybackUrl(primary)) add(primary)
            item.backupPlaybackSources.forEach { raw ->
                val clean = raw.trim()
                if (isSafePlaybackUrl(clean) && none { it.equals(clean, ignoreCase = true) }) {
                    add(clean)
                }
            }
        }
        return urls.mapIndexed { index, url ->
            val fmt = detectSourceFormat(url)
            MediaPlaybackSource(
                url = url,
                label = if (index == 0) "Primary Source (${fmt.label})" else "Backup Source $index (${fmt.label})",
                format = fmt.value,
                isPrimary = index == 0,
                isAuthorized = true,
                status = status
            )
        }
    }

    /**
     * Resolves all authorized full playback sources for an individual TV/Series episode.
     * Strictly NEVER falls back to parent item or trailer URL.
     */
    fun resolveEpisodeFullSources(episode: MediaEpisode): List<MediaPlaybackSource> {
        val status = computeEpisodeAvailability(episode).value
        val urls = buildList {
            val primary = episode.playbackUrl.trim()
            if (isSafePlaybackUrl(primary)) add(primary)
            episode.backupPlaybackSources.forEach { raw ->
                val clean = raw.trim()
                if (isSafePlaybackUrl(clean) && none { it.equals(clean, ignoreCase = true) }) {
                    add(clean)
                }
            }
        }
        return urls.mapIndexed { index, url ->
            val fmt = detectSourceFormat(url)
            MediaPlaybackSource(
                url = url,
                label = if (index == 0) "Primary Source (${fmt.label})" else "Backup Source $index (${fmt.label})",
                format = fmt.value,
                isPrimary = index == 0,
                isAuthorized = true,
                status = status
            )
        }
    }

    /**
     * Returns true ONLY if trailerUrl is a valid URL distinct from full playback sources.
     */
    fun hasDistinctTrailer(item: EntertainmentMediaItem): Boolean {
        val trailer = item.trailerUrl.trim()
        if (!isSafePlaybackUrl(trailer)) return false
        if (trailer.equals(item.authorizedPlaybackSource.trim(), ignoreCase = true)) return false
        return item.backupPlaybackSources.none { it.trim().equals(trailer, ignoreCase = true) }
    }

    /**
     * Strictly computes availability from the actual playback URL(s) and stored status.
     * Content without a valid http(s) URL is never treated as playable.
     */
    fun computeAvailability(item: EntertainmentMediaItem): ContentAvailabilityStatus {
        val raw = ContentAvailabilityStatus.fromRaw(item.availabilityStatus)
        if (item.archived) return ContentAvailabilityStatus.TEMPORARILY_UNAVAILABLE
        if (raw == ContentAvailabilityStatus.TEMPORARILY_UNAVAILABLE) return raw
        if (isResolvablePublicArchiveItem(item)) {
            return if (raw == ContentAvailabilityStatus.SOURCE_MISSING) {
                ContentAvailabilityStatus.SOURCE_MISSING
            } else {
                ContentAvailabilityStatus.AVAILABLE
            }
        }
        if (item.isEpisodic()) {
            return if (item.episodesCount > 0) raw else ContentAvailabilityStatus.SOURCE_MISSING
        }
        val hasDirectUrl = isSafePlaybackUrl(item.authorizedPlaybackSource) ||
            item.backupPlaybackSources.any { isSafePlaybackUrl(it) }
        if (!hasDirectUrl) {
            return ContentAvailabilityStatus.SOURCE_MISSING
        }
        return if (raw == ContentAvailabilityStatus.AVAILABLE) {
            ContentAvailabilityStatus.AVAILABLE
        } else {
            ContentAvailabilityStatus.NOT_YET_VERIFIED
        }
    }

    fun computeEpisodeAvailability(episode: MediaEpisode): ContentAvailabilityStatus {
        val raw = ContentAvailabilityStatus.fromRaw(episode.availabilityStatus)
        if (raw == ContentAvailabilityStatus.TEMPORARILY_UNAVAILABLE) return raw
        val hasEpUrl = isSafePlaybackUrl(episode.playbackUrl) ||
            episode.backupPlaybackSources.any { isSafePlaybackUrl(it) }
        if (!hasEpUrl) return ContentAvailabilityStatus.SOURCE_MISSING
        return if (raw == ContentAvailabilityStatus.AVAILABLE) {
            ContentAvailabilityStatus.AVAILABLE
        } else {
            ContentAvailabilityStatus.NOT_YET_VERIFIED
        }
    }

    fun isPlayableMedia(item: EntertainmentMediaItem): Boolean =
        computeAvailability(item).isPlayable && resolveMediaFullSources(item).isNotEmpty()

    fun isPlayableEpisode(episode: MediaEpisode): Boolean =
        computeEpisodeAvailability(episode).isPlayable && resolveEpisodeFullSources(episode).isNotEmpty()

    fun buildDuplicateKey(contentType: String, title: String, releaseYear: Int): String {
        val slug = title.trim().lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(80)
        val yearPart = if (releaseYear > 0) "_$releaseYear" else ""
        return "${contentType.trim().lowercase()}__${slug}${yearPart}".take(128)
    }

    fun normalizeTitleLower(title: String): String =
        title.trim().lowercase().take(120)

    /**
     * Finds strictly real previous/next episodes inside the ordered list.
     * Never assumes an episode exists just from incrementing an episode number.
     */
    fun findAdjacentEpisodes(episodes: List<MediaEpisode>, currentEpisodeId: String): AdjacentEpisodes {
        if (episodes.isEmpty() || currentEpisodeId.isBlank()) return AdjacentEpisodes()
        val ordered = episodes.sortedWith(compareBy<MediaEpisode> { it.seasonNumber }.thenBy { it.episodeNumber })
        val index = ordered.indexOfFirst { it.id == currentEpisodeId }
        if (index < 0) return AdjacentEpisodes()
        return AdjacentEpisodes(
            previous = ordered.getOrNull(index - 1),
            next = ordered.getOrNull(index + 1)
        )
    }

    /**
     * Cross-category discovery strictly using real shared Genre, Language, or Country metadata.
     * Returns empty if no candidate shares real database attributes.
     */
    fun computeRelatedMedia(
        target: EntertainmentMediaItem,
        candidates: List<EntertainmentMediaItem>,
        maxItems: Int = 10
    ): List<EntertainmentMediaItem> {
        val tGenre = target.genre.trim().lowercase()
        val tLang = target.language.trim().lowercase()
        val tCountry = target.country.trim().lowercase()
        if (tGenre.isEmpty() && tLang.isEmpty() && tCountry.isEmpty()) return emptyList()

        return candidates
            .asSequence()
            .filter { it.id != target.id && !it.archived }
            .mapNotNull { candidate ->
                var score = 0
                if (tGenre.isNotEmpty() && candidate.genre.trim().lowercase() == tGenre) score += 3
                if (tLang.isNotEmpty() && candidate.language.trim().lowercase() == tLang) score += 2
                if (tCountry.isNotEmpty() && candidate.country.trim().lowercase() == tCountry) score += 1
                if (score > 0) candidate to score else null
            }
            .sortedWith(compareByDescending<Pair<EntertainmentMediaItem, Int>> { it.second }
                .thenByDescending { it.first.popular }
                .thenBy { it.first.displayTitle.lowercase() })
            .take(maxItems)
            .map { it.first }
            .toList()
    }

    /**
     * Real database-driven content quality issues for Admin Dashboard.
     */
    fun computeQualityIssues(item: EntertainmentMediaItem): List<ContentQualityIssue> {
        val issues = mutableListOf<ContentQualityIssue>()
        if (item.posterUrl.isBlank()) issues.add(ContentQualityIssue("missing_poster", "Missing Poster"))
        if (item.description.isBlank()) issues.add(ContentQualityIssue("missing_description", "Missing Description"))
        if (item.releaseYear <= 0) issues.add(ContentQualityIssue("missing_year", "Missing Release Year"))
        if (item.rating <= 0.0) issues.add(ContentQualityIssue("missing_rating", "Missing Rating"))
        if (item.trailerUrl.isBlank()) issues.add(ContentQualityIssue("missing_trailer", "Missing Trailer"))
        if (!item.isEpisodic() && resolveMediaFullSources(item).isEmpty()) {
            issues.add(ContentQualityIssue("missing_source", "Missing Source"))
        } else if (item.isEpisodic() && item.episodesCount <= 0) {
            issues.add(ContentQualityIssue("missing_source", "No Episodes Added"))
        }
        if (item.reviewStatus.equals(MediaReviewStatus.NEEDS_REVIEW.value, ignoreCase = true)) {
            issues.add(ContentQualityIssue("needs_review", "Needs Review"))
        }
        return issues
    }

    fun computeQualitySummary(items: List<EntertainmentMediaItem>): ContentQualitySummary {
        var missingPoster = 0
        var missingDescription = 0
        var missingYear = 0
        var missingSource = 0
        var missingRating = 0
        var missingTrailer = 0
        var needsReview = 0
        for (item in items) {
            val codes = computeQualityIssues(item).map { it.code }.toSet()
            if ("missing_poster" in codes) missingPoster++
            if ("missing_description" in codes) missingDescription++
            if ("missing_year" in codes) missingYear++
            if ("missing_source" in codes) missingSource++
            if ("missing_rating" in codes) missingRating++
            if ("missing_trailer" in codes) missingTrailer++
            if ("needs_review" in codes) needsReview++
        }
        val dupGroups = detectDuplicates(items).size
        return ContentQualitySummary(
            totalItems = items.size,
            missingPoster = missingPoster,
            missingDescription = missingDescription,
            missingReleaseYear = missingYear,
            missingSource = missingSource,
            missingRating = missingRating,
            missingTrailer = missingTrailer,
            needsReview = needsReview,
            duplicateGroups = dupGroups
        )
    }

    fun detectDuplicates(items: List<EntertainmentMediaItem>): Map<String, List<EntertainmentMediaItem>> {
        return items
            .groupBy { item ->
                item.duplicateKey.ifBlank {
                    buildDuplicateKey(item.contentType, item.displayTitle.ifBlank { item.originalTitle }, item.releaseYear)
                }
            }
            .filter { (key, group) -> key.isNotBlank() && group.size > 1 }
    }

    fun matchesSubCategory(item: EntertainmentMediaItem, subCategory: String): Boolean {
        val target = subCategory.trim()
        if (target.isEmpty() || target.equals("ALL", ignoreCase = true)) return true
        if (item.subCategory.equals(target, ignoreCase = true)) return true
        return when (target.lowercase()) {
            "bengali" -> item.language.equals("Bengali", ignoreCase = true) ||
                item.subCategory.contains("Bengali", ignoreCase = true) ||
                item.country.equals("BD", ignoreCase = true)
            "bangladesh" -> item.country.equals("BD", ignoreCase = true) ||
                item.country.equals("Bangladesh", ignoreCase = true)
            "indian bengali" -> (item.country.equals("IN", ignoreCase = true) || item.country.equals("India", ignoreCase = true)) &&
                item.language.equals("Bengali", ignoreCase = true)
            "south indian" -> item.subCategory.equals("South Indian", ignoreCase = true) ||
                item.language.lowercase() in setOf("tamil", "telugu", "malayalam", "kannada")
            "tamil", "telugu", "malayalam" -> item.language.equals(target, ignoreCase = true)
            "hindi dubbed" -> item.subCategory.equals("Hindi Dubbed", ignoreCase = true) ||
                item.availableAudioTracks.any { it.contains("Hindi", ignoreCase = true) && !item.subCategory.equals("Bollywood", ignoreCase = true) } ||
                item.availableAudioTracks.any { it.contains("Hindi", ignoreCase = true) && it.contains("Dub", ignoreCase = true) }
            "bengali dubbed" -> item.subCategory.equals("Bengali Dubbed", ignoreCase = true) ||
                item.availableAudioTracks.any { it.contains("Bengali", ignoreCase = true) && it.contains("Dub", ignoreCase = true) }
            "korean", "korean web series" -> item.language.equals("Korean", ignoreCase = true) ||
                item.country.equals("KR", ignoreCase = true) ||
                item.subCategory.contains("Korean", ignoreCase = true)
            "chinese" -> item.language.equals("Chinese", ignoreCase = true) || item.country.equals("CN", ignoreCase = true) ||
                item.subCategory.contains("Chinese", ignoreCase = true)
            "japanese" -> item.language.equals("Japanese", ignoreCase = true) || item.country.equals("JP", ignoreCase = true) ||
                item.subCategory.contains("Japanese", ignoreCase = true)
            "turkish", "turkish web series" -> item.language.equals("Turkish", ignoreCase = true) ||
                item.country.equals("TR", ignoreCase = true) ||
                item.subCategory.contains("Turkish", ignoreCase = true)
            "indian web series" -> item.country.equals("IN", ignoreCase = true) ||
                item.language.lowercase() in setOf("hindi", "tamil", "telugu", "bengali", "malayalam") ||
                item.subCategory.contains("Indian", ignoreCase = true) ||
                item.subCategory.contains("Hindi", ignoreCase = true)
            "international", "international web series" -> item.country.uppercase() !in setOf("BD", "IN", "US") ||
                item.subCategory.contains("International", ignoreCase = true)
            "kids", "kids animation" -> item.genre.contains("Kids", ignoreCase = true) ||
                item.genre.contains("Family", ignoreCase = true) ||
                item.subCategory.contains("Kids", ignoreCase = true)
            "classic cartoon" -> item.subCategory.contains("Classic", ignoreCase = true)
            "modern animation" -> item.subCategory.contains("Modern", ignoreCase = true) ||
                item.subCategory.contains("New", ignoreCase = true) ||
                item.subCategory.contains("3D", ignoreCase = true)
            "international animation" -> item.subCategory.contains("International", ignoreCase = true) ||
                (item.contentType.equals("cartoon", ignoreCase = true) && item.country.uppercase() !in setOf("US", "GB"))
            "cartoon movies", "animated movies" -> !item.isEpisodic() &&
                !item.contentType.equals("anime", ignoreCase = true)
            "cartoon series" -> item.isEpisodic() &&
                !item.contentType.equals("anime", ignoreCase = true)
            "anime movies" -> (item.contentType.equals("anime", ignoreCase = true) ||
                item.subCategory.contains("Anime", ignoreCase = true) ||
                item.genre.contains("Anime", ignoreCase = true)) && !item.isEpisodic()
            "anime series" -> (item.contentType.equals("anime", ignoreCase = true) ||
                item.subCategory.contains("Anime", ignoreCase = true) ||
                item.genre.contains("Anime", ignoreCase = true)) && item.isEpisodic()
            "popular animation", "popular web series", "popular tv shows" ->
                item.popular || item.viewCount > 0L || item.rating >= 6.0
            "trending cartoons", "trending web series", "trending tv shows" ->
                item.trending || item.popular || item.rating >= 6.0
            "top rated", "top rated series" ->
                item.rating >= 7.0 || item.popular
            "latest series" ->
                item.releaseYear >= 2022 || item.trending
            "science fiction" ->
                item.genre.contains("Science Fiction", ignoreCase = true) ||
                    item.genre.contains("Sci-Fi", ignoreCase = true) ||
                    item.subCategory.contains("Sci-Fi", ignoreCase = true)
            "action", "adventure", "comedy", "drama", "horror", "romance", "thriller",
            "fantasy", "mystery", "documentary", "animation", "sci-fi", "crime", "family" ->
                item.genre.contains(target, ignoreCase = true) || item.subCategory.contains(target, ignoreCase = true)
            else -> item.subCategory.contains(target, ignoreCase = true) || item.genre.contains(target, ignoreCase = true)
        }
    }

    fun generateGlobalContentAuditReport(
        channels: List<Channel>,
        mediaItems: List<EntertainmentMediaItem>,
        episodesByMediaId: Map<String, List<MediaEpisode>> = emptyMap(),
        tmdbConfigured: Boolean = false,
        generatedAtMs: Long = System.currentTimeMillis()
    ): GlobalContentAuditReport {
        val bd = channels.filter { it.countryCode.equals("BD", ignoreCase = true) }
        val liveCountries = channels.map { it.countryCode.trim().uppercase() }.filter { it.isNotEmpty() }.toSet()
        val liveDupGroups = channels
            .groupBy { "${it.countryCode.uppercase()}_${it.name.trim().lowercase()}" }
            .count { it.key.length > 1 && it.value.size > 1 }

        fun auditMediaType(type: EntertainmentContentType): MediaCategoryAuditSummary {
            val subset = mediaItems.filter { it.contentType.equals(type.value, ignoreCase = true) }
            val playable = subset.count {
                if (it.isEpisodic()) {
                    val eps = episodesByMediaId[it.id].orEmpty()
                    if (eps.isNotEmpty()) eps.any { ep -> isPlayableEpisode(ep) } else it.episodesCount > 0
                } else {
                    isPlayableMedia(it)
                }
            }
            val sourceMissing = subset.count { computeAvailability(it) == ContentAvailabilityStatus.SOURCE_MISSING }
            val missingMeta = subset.count {
                it.posterUrl.isBlank() || it.description.isBlank() || it.releaseYear <= 0 || it.rating <= 0.0 || it.trailerUrl.isBlank()
            }
            val epCount = subset.sumOf { item ->
                val mapCount = episodesByMediaId[item.id]?.size ?: 0
                maxOf(mapCount, item.episodesCount)
            }
            return MediaCategoryAuditSummary(
                contentType = type.value,
                totalItems = subset.size,
                playableItems = playable,
                sourceMissingItems = sourceMissing,
                missingMetadataItems = missingMeta,
                duplicateGroups = detectDuplicates(subset).size,
                seasonsCount = subset.sumOf { it.seasonsCount },
                episodesCount = epCount
            )
        }

        val moviesAudit = auditMediaType(EntertainmentContentType.MOVIE)
        val seriesAudit = auditMediaType(EntertainmentContentType.SERIES)
        val webSeriesAudit = auditMediaType(EntertainmentContentType.WEB_SERIES)
        val cartoonsAudit = auditMediaType(EntertainmentContentType.CARTOON)
        val animeAudit = auditMediaType(EntertainmentContentType.ANIME)
        val qualitySummary = computeQualitySummary(mediaItems)
        val allEpisodes = episodesByMediaId.values.flatten()
        val missingEpThumbs = allEpisodes.count { it.thumbnailUrl.isBlank() }

        return GlobalContentAuditReport(
            generatedAtMs = generatedAtMs,
            totalLiveChannels = channels.size,
            liveCountryCount = liveCountries.size,
            livePlayableChannels = channels.count { it.isLivePlayable },
            liveVerifiedChannels = channels.count { it.streamVerified || it.healthStatus == "healthy" },
            liveAuthRequiredChannels = channels.count { it.isAuthRequired || it.isHttp403 },
            liveBrokenOrOfflineChannels = channels.count { it.isHttp404 || it.isTempUnavailable || it.isOffline },
            liveInvalidUrlChannels = channels.count { it.isInvalidUrl },
            liveNotTestedChannels = channels.count { it.isLivePlayable && !it.streamVerified && it.healthStatus != "healthy" },
            liveDuplicateGroups = liveDupGroups,
            bdTotalChannels = bd.size,
            bdLivePlayableChannels = bd.count { it.isLivePlayable },
            bdAuthRequiredChannels = bd.count { it.isAuthRequired || it.isHttp403 },
            bdBrokenOrOfflineChannels = bd.count { it.isHttp404 || it.isTempUnavailable || it.isOffline },
            moviesAudit = moviesAudit,
            seriesAudit = seriesAudit,
            webSeriesAudit = webSeriesAudit,
            cartoonsAudit = cartoonsAudit,
            animeAudit = animeAudit,
            totalMediaItems = mediaItems.size,
            totalPlayableMedia = moviesAudit.playableItems + seriesAudit.playableItems + webSeriesAudit.playableItems + cartoonsAudit.playableItems + animeAudit.playableItems,
            totalMediaDuplicates = qualitySummary.duplicateGroups,
            totalMissingMetadata = qualitySummary.missingPoster + qualitySummary.missingDescription + qualitySummary.missingReleaseYear,
            totalMissingSources = qualitySummary.missingSource,
            episodeThumbnailsMissing = missingEpThumbs,
            tmdbConfigured = tmdbConfigured
        )
    }

    fun applyClientFilter(items: List<EntertainmentMediaItem>, filter: MediaFilter): List<EntertainmentMediaItem> {
        val q = filter.searchQuery.trim().lowercase()
        val filtered = items.filter { item ->
            (filter.includeArchived || !item.archived) &&
                countryMatches(item.country, filter.country) &&
                (filter.language == "ALL" || item.language.equals(filter.language, ignoreCase = true) ||
                    item.availableAudioTracks.any { it.contains(filter.language, ignoreCase = true) }) &&
                (filter.genre == "ALL" || matchesGenre(item, filter.genre)) &&
                matchesSubCategory(item, filter.subCategory) &&
                (filter.releaseYear <= 0 || item.releaseYear == filter.releaseYear) &&
                (filter.minRating <= 0.0 || item.rating >= filter.minRating) &&
                (filter.mediaForm == "ALL" || item.mediaForm.equals(filter.mediaForm, ignoreCase = true)) &&
                (filter.availability == "ALL" || computeAvailability(item).value == filter.availability) &&
                (!filter.playableOnly ||
                    isPlayableMedia(item) ||
                    isResolvablePublicArchiveItem(item) ||
                    (item.isEpisodic() && item.episodesCount > 0 && computeAvailability(item).isPlayable)) &&
                (q.isEmpty() ||
                    item.displayTitle.lowercase().contains(q) ||
                    item.originalTitle.lowercase().contains(q) ||
                    item.genre.lowercase().contains(q) ||
                    item.subCategory.lowercase().contains(q) ||
                    item.country.lowercase().contains(q) ||
                    item.language.lowercase().contains(q) ||
                    item.availableAudioTracks.any { it.lowercase().contains(q) } ||
                    item.director.lowercase().contains(q) ||
                    item.cast.any { it.lowercase().contains(q) })
        }
        return when (filter.sortOption) {
            MediaSortOption.TITLE_ASC -> filtered.sortedBy { it.displayTitle.ifBlank { it.originalTitle }.lowercase() }
            MediaSortOption.NEWEST -> filtered.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            MediaSortOption.POPULAR -> filtered.sortedWith(
                compareByDescending<EntertainmentMediaItem> { it.popular }
                    .thenByDescending { it.viewCount }
                    .thenBy { it.displayTitle.lowercase() }
            )
            MediaSortOption.TOP_RATED -> filtered.sortedWith(
                compareByDescending<EntertainmentMediaItem> { it.rating }
                    .thenByDescending { it.viewCount }
                    .thenBy { it.displayTitle.lowercase() }
            )
            MediaSortOption.YEAR_DESC -> filtered.sortedWith(
                compareByDescending<EntertainmentMediaItem> { it.releaseYear }
                    .thenBy { it.displayTitle.lowercase() }
            )
        }
    }

    fun matchesGenre(item: EntertainmentMediaItem, genreFilter: String): Boolean {
        val g = genreFilter.trim()
        if (g.isEmpty() || g.equals("ALL", ignoreCase = true)) return true
        if (item.genre.contains(g, ignoreCase = true) || item.subCategory.contains(g, ignoreCase = true)) return true
        return when (g.lowercase()) {
            "science fiction", "sci-fi" ->
                item.genre.contains("Sci-Fi", ignoreCase = true) || item.genre.contains("Science Fiction", ignoreCase = true)
            "action & adventure" ->
                item.genre.contains("Action", ignoreCase = true) || item.genre.contains("Adventure", ignoreCase = true)
            "sci-fi & fantasy" ->
                item.genre.contains("Sci-Fi", ignoreCase = true) || item.genre.contains("Science Fiction", ignoreCase = true) || item.genre.contains("Fantasy", ignoreCase = true)
            else -> false
        }
    }

    fun countryMatches(itemCountry: String, filterCountry: String): Boolean {
        val rawFilter = filterCountry.trim()
        if (rawFilter.isEmpty() || rawFilter.equals("ALL", ignoreCase = true)) return true
        val rawItem = itemCountry.trim()
        if (rawItem.isEmpty()) return false
        if (rawItem.equals(rawFilter, ignoreCase = true)) return true
        val itemCanon = canonicalCountryKey(rawItem)
        val filterCanon = canonicalCountryKey(rawFilter)
        return itemCanon == filterCanon || rawItem.contains(rawFilter, ignoreCase = true)
    }

    private fun canonicalCountryKey(raw: String): String = when (raw.trim().lowercase()) {
        "bd", "bangladesh" -> "BD"
        "in", "india" -> "IN"
        "us", "usa", "united states", "united states of america" -> "US"
        "gb", "uk", "united kingdom", "great britain" -> "GB"
        "kr", "south korea", "korea", "republic of korea" -> "KR"
        "tr", "turkey", "turkiye", "türkiye" -> "TR"
        "jp", "japan" -> "JP"
        "pk", "pakistan" -> "PK"
        "cn", "china" -> "CN"
        "fr", "france" -> "FR"
        "de", "germany" -> "DE"
        "es", "spain" -> "ES"
        "it", "italy" -> "IT"
        "ca", "canada" -> "CA"
        "au", "australia" -> "AU"
        "sa", "saudi arabia" -> "SA"
        "ae", "uae", "united arab emirates" -> "AE"
        "id", "indonesia" -> "ID"
        "my", "malaysia" -> "MY"
        else -> raw.trim().uppercase()
    }

    fun formatDuration(durationMs: Long): String {
        val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (hours > 0L) "%d:%02d:%02d".format(hours, mins, secs) else "%d:%02d".format(mins, secs)
    }
}

fun EntertainmentMediaItem.isEpisodic(): Boolean =
    mediaForm.equals("episodic", ignoreCase = true) ||
        contentType.equals(EntertainmentContentType.SERIES.value, ignoreCase = true) ||
        contentType.equals(EntertainmentContentType.WEB_SERIES.value, ignoreCase = true)
