package com.example.data.network

import android.util.Log
import com.example.data.model.ContentAvailabilityStatus
import com.example.data.model.EntertainmentContentType
import com.example.data.model.EntertainmentDomainHelpers
import com.example.data.model.EntertainmentMediaItem
import com.example.data.model.MediaEpisode
import com.example.data.model.MediaFilter
import com.example.data.model.MediaReviewStatus
import com.example.data.model.MediaSeason
import com.example.data.model.MediaSortOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Legal, zero-API-key public video source powered by the official Internet Archive
 * Search & Metadata APIs (https://archive.org).
 *
 * Strictly restricted to public-domain, Creative Commons, and classic pre-1970/1979
 * open-license collections with family-safe filtering.
 *
 * Exact direct HTTPS .mp4 playback URLs are resolved lazily via /metadata/{identifier}
 * when a title is opened so browse cards never rely on guessed filenames.
 */
object InternetArchiveVodService {

    private const val TAG = "InternetArchiveVod"
    private const val SEARCH_BASE = "https://archive.org/advancedsearch.php"
    private const val METADATA_BASE = "https://archive.org/metadata"
    private const val DOWNLOAD_BASE = "https://archive.org/download"
    private const val THUMB_BASE = "https://archive.org/services/img"
    private const val USER_AGENT = "GlobalLiveIPTV/2.0 (Android; Legal Public Archive Player)"

    private const val CACHE_TTL_MS = 15 * 60_000L
    private const val MAX_SEARCH_CACHE_ENTRIES = 64
    private const val MAX_DETAIL_CACHE_ENTRIES = 64
    private const val MAX_EPISODES = 100
    private const val MIN_VIDEO_BYTES = 500_000L

    private val BLOCKED_KEYWORDS = setOf(
        "sex", "sexual", "nude", "nudity", "xxx", "porn", "erotic", "erotica",
        "adult film", "adult only", "nsfw", "hentai", "playboy", "stripper",
        "fetish", "softcore", "hardcore", "burlesque", "reefer madness",
        "cocaine fiends", "marihuana", "drug scare", "orgy", "prostitut",
        "khutbah", "tafsir", "islamic lecture", "waz mahfil", "sermon", "preaching",
        "church service", "bible study", "mass service"
    )

    private val BLOCKED_QUERY_EXCLUSIONS =
        "-subject:sex -subject:adult -subject:erotic -subject:erotica -subject:nude " +
            "-subject:xxx -subject:porn -title:sex -title:xxx -title:nude -title:erotic " +
            "-title:hentai -title:waz -title:khutbah -title:tafsir -title:sermon -title:lecture"

    private val SUPPORTED_EXTENSIONS = setOf("mp4", "m4v", "webm", "ogv")

    private val QUALITY_SUFFIX_REGEX = Regex(
        "(_512kb|_256kb|_128kb|_h264|_hi|_lo|_hd|_sd|_ia|_web|_mobile|_low|_high|_1080p|_720p|_480p|_360p)$",
        RegexOption.IGNORE_CASE
    )

    private data class CachedSearch(
        val expiresAtMs: Long,
        val result: ArchiveLookupResult.Success
    )

    private data class CachedDetail(
        val expiresAtMs: Long,
        val result: ArchiveDetailResult
    )

    private val searchCache = object : LinkedHashMap<String, CachedSearch>(MAX_SEARCH_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedSearch>?): Boolean =
            size > MAX_SEARCH_CACHE_ENTRIES
    }

    private val detailCache = object : LinkedHashMap<String, CachedDetail>(MAX_DETAIL_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedDetail>?): Boolean =
            size > MAX_DETAIL_CACHE_ENTRIES
    }

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(22, TimeUnit.SECONDS)
            .applySafeNetworkPolicy(requireHttps = true)
            .build()
    }

    private fun executeWithTransientRetry(request: Request): okhttp3.Response {
        val first = client.newCall(request).execute()
        if (first.code !in setOf(502, 503, 504)) {
            return first
        }
        first.close()
        Thread.sleep(350L)
        return client.newCall(request).execute()
    }

    sealed interface ArchiveLookupResult {
        data class Success(
            val items: List<EntertainmentMediaItem>,
            val page: Int = 1,
            val totalPages: Int = 1,
            val totalResults: Int = items.size
        ) : ArchiveLookupResult {
            val hasMorePages: Boolean get() = page < totalPages && items.isNotEmpty()
        }

        data class Error(val message: String) : ArchiveLookupResult
    }

    data class ArchiveDetailResult(
        val item: EntertainmentMediaItem? = null,
        val releaseDate: String = "",
        val seasons: List<MediaSeason> = emptyList(),
        val episodes: List<MediaEpisode> = emptyList(),
        val errorMessage: String? = null
    )

    internal data class ParsedArchiveVideoFile(
        val name: String,
        val format: String,
        val url: String,
        val sizeBytes: Long,
        val durationSeconds: Double,
        val priorityScore: Int,
        val groupKey: String,
        val cleanTitle: String
    )

    suspend fun searchPlayableMedia(
        contentType: EntertainmentContentType,
        filter: MediaFilter = MediaFilter(),
        page: Int = 1,
        rows: Int = 20
    ): ArchiveLookupResult = withContext(Dispatchers.IO) {
        val safePage = page.coerceAtLeast(1)
        val safeRows = rows.coerceIn(1, 50)
        val query = buildArchiveQuery(contentType, filter)
        val sortParam = when (filter.sortOption) {
            MediaSortOption.YEAR_DESC -> "year desc"
            MediaSortOption.TITLE_ASC -> "titleSorter asc"
            MediaSortOption.NEWEST -> "publicdate desc"
            MediaSortOption.TOP_RATED -> "avg_rating desc"
            MediaSortOption.POPULAR -> "downloads desc"
        }

        val cacheKey = "${contentType.value}|$safePage|$safeRows|$sortParam|$query"
        val now = System.currentTimeMillis()
        synchronized(searchCache) {
            searchCache[cacheKey]?.let { entry ->
                if (now < entry.expiresAtMs) return@withContext entry.result
            }
        }

        val encodedQuery = URLEncoder.encode(query, "UTF-8")
        val encodedSort = URLEncoder.encode(sortParam, "UTF-8")
        val url = "$SEARCH_BASE?q=$encodedQuery" +
            "&fl[]=identifier&fl[]=title&fl[]=description&fl[]=year&fl[]=date" +
            "&fl[]=subject&fl[]=language&fl[]=creator&fl[]=downloads&fl[]=licenseurl" +
            "&fl[]=collection&fl[]=avg_rating" +
            "&sort[]=$encodedSort&rows=$safeRows&page=$safePage&output=json"

        runCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build()
            executeWithTransientRetry(request).use { response ->
                if (!response.isSuccessful) {
                    return@runCatching ArchiveLookupResult.Error("Public Archive HTTP ${response.code}")
                }
                val body = response.body?.string().orEmpty()
                val parsed = parseSearchResponseJson(
                    json = body,
                    contentType = contentType,
                    page = safePage,
                    rows = safeRows
                )
                synchronized(searchCache) {
                    searchCache[cacheKey] = CachedSearch(
                        expiresAtMs = System.currentTimeMillis() + CACHE_TTL_MS,
                        result = parsed
                    )
                }
                parsed
            }
        }.getOrElse { err ->
            Log.w(TAG, "Archive search failed: ${err.localizedMessage}")
            ArchiveLookupResult.Error(err.localizedMessage ?: "Unable to reach public video archive.")
        }
    }

    suspend fun fetchPlayableDetails(
        identifier: String,
        contentType: EntertainmentContentType = EntertainmentContentType.MOVIE,
        fallbackItem: EntertainmentMediaItem? = null
    ): ArchiveDetailResult = withContext(Dispatchers.IO) {
        val cleanId = identifier.removePrefix("ia_").trim()
        if (cleanId.isEmpty() || !cleanId.matches(Regex("^[a-zA-Z0-9._-]+$"))) {
            return@withContext ArchiveDetailResult(errorMessage = "Invalid archive identifier.")
        }
        val cacheKey = "${contentType.value}|$cleanId"
        val now = System.currentTimeMillis()
        synchronized(detailCache) {
            detailCache[cacheKey]?.let { entry ->
                if (now < entry.expiresAtMs) return@withContext entry.result
            }
        }

        val url = "$METADATA_BASE/${encodeArchivePathSegment(cleanId)}"
        runCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build()
            executeWithTransientRetry(request).use { response ->
                if (!response.isSuccessful) {
                    return@runCatching ArchiveDetailResult(
                        errorMessage = "Public Archive metadata unavailable (HTTP ${response.code})."
                    )
                }
                val body = response.body?.string().orEmpty()
                val parsed = parseMetadataFilesToPlayable(
                    identifier = cleanId,
                    json = body,
                    contentType = contentType,
                    fallbackItem = fallbackItem
                )
                synchronized(detailCache) {
                    detailCache[cacheKey] = CachedDetail(
                        expiresAtMs = System.currentTimeMillis() + CACHE_TTL_MS,
                        result = parsed
                    )
                }
                parsed
            }
        }.getOrElse { err ->
            Log.w(TAG, "Archive metadata fetch failed for $cleanId: ${err.localizedMessage}")
            ArchiveDetailResult(errorMessage = err.localizedMessage ?: "Unable to load video stream details.")
        }
    }

    internal fun buildArchiveQuery(
        contentType: EntertainmentContentType,
        filter: MediaFilter
    ): String {
        val licenseClause = when (contentType) {
            EntertainmentContentType.MOVIE,
            EntertainmentContentType.CARTOON ->
                "(licenseurl:*publicdomain* OR licenseurl:*creativecommons* OR year:[1910 TO 1969])"
            EntertainmentContentType.SERIES ->
                "(licenseurl:*publicdomain* OR licenseurl:*creativecommons* OR year:[1940 TO 1979])"
            EntertainmentContentType.ANIME,
            EntertainmentContentType.WEB_SERIES ->
                "(licenseurl:*publicdomain* OR licenseurl:*creativecommons*)"
            else ->
                "(licenseurl:*publicdomain* OR licenseurl:*creativecommons* OR year:[1910 TO 1969])"
        }

        val baseCollection = when (contentType) {
            EntertainmentContentType.MOVIE -> "collection:feature_films"
            EntertainmentContentType.CARTOON -> "collection:animationandcartoons"
            EntertainmentContentType.ANIME -> "(collection:animationandcartoons OR subject:anime) AND (subject:anime OR subject:japan OR title:anime)"
            EntertainmentContentType.SERIES -> "(collection:classic_tv OR collection:television)"
            EntertainmentContentType.WEB_SERIES -> "(subject:\"web series\" OR subject:series OR subject:episodes OR subject:\"short film\" OR collection:opensource_movies)"
            else -> "collection:feature_films"
        }

        val parts = mutableListOf(
            "mediatype:movies",
            "(format:\"h.264\" OR format:\"MPEG4\")",
            baseCollection,
            licenseClause,
            BLOCKED_QUERY_EXCLUSIONS
        )

        val cleanSearch = filter.searchQuery.trim()
            .replace(Regex("[^a-zA-Z0-9\\s\\u0980-\\u09FF'-]"), " ")
            .trim()
        if (cleanSearch.isNotEmpty()) {
            val escaped = cleanSearch.split(Regex("\\s+")).filter { it.isNotBlank() }.take(5)
                .joinToString(" AND ") { "\"$it\"" }
            if (escaped.isNotEmpty()) {
                parts += "($escaped)"
            }
        }

        val sub = filter.subCategory.trim().lowercase(Locale.ROOT)
        if (sub.isNotEmpty() && sub != "all") {
            val subClause = when {
                sub.contains("bengali") || sub.contains("bangladesh") -> "(language:bengali OR language:ben OR title:bengali OR subject:bengali OR subject:bangla OR subject:natok)"
                sub.contains("hindi") || sub.contains("indian") || sub.contains("bollywood") -> "(language:hindi OR language:hin OR subject:india OR subject:indian OR subject:hindi)"
                sub.contains("korean") -> "(language:korean OR language:kor OR subject:korea OR subject:korean)"
                sub.contains("turkish") -> "(language:turkish OR language:tur OR subject:turkey OR subject:turkish)"
                sub.contains("japanese") || sub.contains("anime") -> "(language:japanese OR language:jpn OR subject:japan OR subject:anime)"
                sub.contains("kids") -> "(subject:kids OR subject:children OR subject:family OR subject:cartoon)"
                sub.contains("comedy") -> "(subject:comedy OR description:comedy)"
                sub.contains("action") -> "(subject:action OR subject:adventure)"
                sub.contains("drama") -> "(subject:drama OR description:drama)"
                sub.contains("horror") -> "(subject:horror OR description:horror)"
                sub.contains("documentary") -> "(subject:documentary)"
                sub.contains("sci-fi") || sub.contains("science fiction") -> "(subject:\"sci-fi\" OR subject:\"science fiction\")"
                else -> null
            }
            if (subClause != null) parts += subClause
        }

        if (filter.genre != "ALL" && filter.genre.isNotBlank()) {
            val g = filter.genre.trim().lowercase(Locale.ROOT)
            val safeGenre = g.replace(Regex("[^a-z0-9\\s-]"), "").trim()
            if (safeGenre.isNotEmpty() && safeGenre != "animation") {
                parts += "subject:\"$safeGenre\""
            }
        }

        if (filter.language != "ALL" && filter.language.isNotBlank()) {
            val lang = filter.language.trim().lowercase(Locale.ROOT)
            parts += "(language:$lang OR subject:$lang)"
        }

        if (filter.releaseYear > 1900) {
            parts += "year:${filter.releaseYear}"
        }

        return parts.joinToString(" AND ")
    }

    internal fun parseSearchResponseJson(
        json: String,
        contentType: EntertainmentContentType,
        page: Int,
        rows: Int
    ): ArchiveLookupResult.Success {
        val root = JSONObject(json)
        val responseObj = root.optJSONObject("response")
            ?: return ArchiveLookupResult.Success(emptyList(), page = page, totalPages = 1, totalResults = 0)
        val totalFound = responseObj.optInt("numFound", 0).coerceAtLeast(0)
        val docs = responseObj.optJSONArray("docs") ?: JSONArray()

        val items = buildList {
            for (i in 0 until docs.length()) {
                val doc = docs.optJSONObject(i) ?: continue
                val identifier = doc.optString("identifier").trim()
                if (identifier.isEmpty()) continue
                val licenseUrl = firstString(doc, "licenseurl").trim()
                if (isRestrictedOrNonOpenLicense(licenseUrl)) continue
                val title = firstString(doc, "title").trim().ifBlank { identifier.replace('_', ' ') }
                val description = firstString(doc, "description").trim().replace(Regex("<[^>]+>"), " ").trim()
                val subjects = stringList(doc, "subject")
                if (!isFamilySafeArchiveEntry(title, description, subjects)) continue

                val year = extractYear(firstString(doc, "year").ifBlank { firstString(doc, "date") })
                val langRaw = firstString(doc, "language").trim()
                val language = normalizeLanguage(langRaw)
                val genre = deriveGenre(contentType, subjects)
                val creator = firstString(doc, "creator").trim()
                val downloads = doc.optLong("downloads", 0L)
                val avgRating = doc.optDouble("avg_rating", 0.0).let { if (it.isNaN() || it <= 0.0) 0.0 else (it * 2.0).coerceAtMost(10.0) }
                val isEpisodicType = contentType == EntertainmentContentType.SERIES ||
                    contentType == EntertainmentContentType.WEB_SERIES
                val compositeId = "ia_$identifier"

                add(
                    EntertainmentMediaItem(
                        id = compositeId,
                        contentId = compositeId,
                        originalTitle = title,
                        displayTitle = title,
                        titleLower = title.lowercase(Locale.ROOT),
                        contentType = contentType.value,
                        mediaForm = if (isEpisodicType) "episodic" else "standalone",
                        country = inferCountryFromLanguage(language),
                        language = language,
                        releaseYear = year,
                        genre = genre,
                        subCategory = "Free Public Archive",
                        posterUrl = "$THUMB_BASE/${encodeArchivePathSegment(identifier)}",
                        backdropUrl = "$THUMB_BASE/${encodeArchivePathSegment(identifier)}",
                        description = description.take(600),
                        director = creator.take(100),
                        rating = avgRating,
                        viewCount = downloads,
                        popular = downloads >= 5000L,
                        trending = downloads >= 20000L,
                        providerId = EntertainmentDomainHelpers.PROVIDER_INTERNET_ARCHIVE,
                        downloadAllowed = true,
                        seasonsCount = if (isEpisodicType) 1 else 0,
                        episodesCount = if (isEpisodicType) 1 else 0,
                        availabilityStatus = ContentAvailabilityStatus.AVAILABLE.value,
                        reviewStatus = MediaReviewStatus.APPROVED.value,
                        metadataSource = "internet_archive_public"
                    )
                )
            }
        }

        val totalPages = if (totalFound <= 0) 1 else ((totalFound + rows - 1) / rows).coerceAtLeast(1)
        return ArchiveLookupResult.Success(
            items = items.distinctBy { it.id },
            page = page,
            totalPages = totalPages,
            totalResults = totalFound
        )
    }

    internal fun parseMetadataFilesToPlayable(
        identifier: String,
        json: String,
        contentType: EntertainmentContentType,
        fallbackItem: EntertainmentMediaItem? = null
    ): ArchiveDetailResult {
        val root = JSONObject(json)
        val meta = root.optJSONObject("metadata") ?: JSONObject()
        val filesArr = root.optJSONArray("files") ?: JSONArray()

        val title = firstString(meta, "title").trim()
            .ifBlank { fallbackItem?.displayTitle.orEmpty() }
            .ifBlank { identifier.replace('_', ' ') }
        val description = firstString(meta, "description").trim()
            .replace(Regex("<[^>]+>"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifBlank { fallbackItem?.description.orEmpty() }
        val dateStr = firstString(meta, "date").ifBlank { firstString(meta, "year") }.trim()
        val year = extractYear(dateStr).takeIf { it > 0 } ?: (fallbackItem?.releaseYear ?: 0)
        val subjects = stringList(meta, "subject")
        val lang = normalizeLanguage(firstString(meta, "language").trim()).ifBlank { fallbackItem?.language.orEmpty() }
        val creator = firstString(meta, "creator").trim().ifBlank { fallbackItem?.director.orEmpty() }
        val genre = deriveGenre(contentType, subjects).ifBlank { fallbackItem?.genre.orEmpty() }
        val licenseUrl = firstString(meta, "licenseurl").trim()
        val isDark = root.optBoolean("is_dark", false) ||
            meta.optBoolean("is_dark", false)
        val isAccessRestricted = meta.optBoolean("access-restricted-item", false) ||
            firstString(meta, "access-restricted-item").equals("true", ignoreCase = true)

        if (isDark || isAccessRestricted || isRestrictedOrNonOpenLicense(licenseUrl) ||
            !isFamilySafeArchiveEntry(title, description, subjects)
        ) {
            val reason = when {
                isDark -> "This public archive item is darkened (is_dark=true) and cannot be streamed."
                isAccessRestricted -> "This archive item is access-restricted and cannot be streamed."
                isRestrictedOrNonOpenLicense(licenseUrl) -> "This item has a restricted license and cannot be streamed."
                else -> "This item was filtered by family-safe content policy."
            }
            val blockedItem = (fallbackItem ?: EntertainmentMediaItem()).copy(
                id = "ia_$identifier",
                contentId = "ia_$identifier",
                displayTitle = title,
                originalTitle = title,
                contentType = contentType.value,
                description = description,
                releaseYear = year,
                language = lang,
                genre = genre,
                director = creator,
                posterUrl = fallbackItem?.posterUrl?.ifBlank { "$THUMB_BASE/${encodeArchivePathSegment(identifier)}" }
                    ?: "$THUMB_BASE/${encodeArchivePathSegment(identifier)}",
                providerId = EntertainmentDomainHelpers.PROVIDER_INTERNET_ARCHIVE,
                authorizedPlaybackSource = "",
                backupPlaybackSources = emptyList(),
                availabilityStatus = ContentAvailabilityStatus.SOURCE_MISSING.value
            )
            return ArchiveDetailResult(
                item = blockedItem,
                releaseDate = dateStr,
                errorMessage = reason
            )
        }

        val candidateFiles = mutableListOf<ParsedArchiveVideoFile>()
        for (i in 0 until filesArr.length()) {
            val f = filesArr.optJSONObject(i) ?: continue
            val name = f.optString("name").trim()
            if (name.isEmpty()) continue
            val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
            if (ext !in SUPPORTED_EXTENSIONS) continue

            val lowerName = name.lowercase(Locale.ROOT)
            if (lowerName.contains("_thumb") || lowerName.contains(".thumbs/") || lowerName.contains("preview_")) {
                continue
            }

            val sizeBytes = f.optString("size").toLongOrNull() ?: f.optLong("size", 0L)
            if (sizeBytes in 1L until MIN_VIDEO_BYTES) continue

            val format = f.optString("format").trim()
            val durationSec = parseDurationSeconds(f.optString("length"))
            val priority = scoreVideoFormat(format, ext, lowerName)
            val baseStem = name.substringAfterLast('/').substringBeforeLast('.')
            val groupKey = baseStem.replace(QUALITY_SUFFIX_REGEX, "").lowercase(Locale.ROOT).trim()
            val encodedRelPath = name.split('/').joinToString("/") { encodeArchivePathSegment(it) }
            val streamUrl = "$DOWNLOAD_BASE/${encodeArchivePathSegment(identifier)}/$encodedRelPath"
            val epTitle = f.optString("title").trim()
                .ifBlank { baseStem.replace(QUALITY_SUFFIX_REGEX, "").replace('_', ' ').replace('-', ' ').trim() }
                .ifBlank { title }

            candidateFiles += ParsedArchiveVideoFile(
                name = name,
                format = format,
                url = streamUrl,
                sizeBytes = sizeBytes,
                durationSeconds = durationSec,
                priorityScore = priority,
                groupKey = groupKey.ifBlank { name.lowercase(Locale.ROOT) },
                cleanTitle = epTitle
            )
        }

        // Remove obvious trailers/samples when real full videos are present
        val nonSample = candidateFiles.filterNot {
            val ln = it.name.lowercase(Locale.ROOT)
            ln.contains("trailer") || ln.contains("sample")
        }
        val effectiveFiles = if (nonSample.isNotEmpty()) nonSample else candidateFiles

        if (effectiveFiles.isEmpty()) {
            val noSourceItem = (fallbackItem ?: EntertainmentMediaItem()).copy(
                id = "ia_$identifier",
                contentId = "ia_$identifier",
                displayTitle = title,
                originalTitle = title,
                contentType = contentType.value,
                description = description,
                releaseYear = year,
                language = lang,
                genre = genre,
                director = creator,
                posterUrl = fallbackItem?.posterUrl?.ifBlank { "$THUMB_BASE/${encodeArchivePathSegment(identifier)}" }
                    ?: "$THUMB_BASE/${encodeArchivePathSegment(identifier)}",
                providerId = EntertainmentDomainHelpers.PROVIDER_INTERNET_ARCHIVE,
                authorizedPlaybackSource = "",
                backupPlaybackSources = emptyList(),
                availabilityStatus = ContentAvailabilityStatus.SOURCE_MISSING.value
            )
            return ArchiveDetailResult(
                item = noSourceItem,
                releaseDate = dateStr,
                errorMessage = "No direct H.264/MP4 stream file was found in this public archive item."
            )
        }

        // Group quality variants of the exact same video together
        val groupedByVideo = effectiveFiles.groupBy { it.groupKey }
        val compositeId = "ia_$identifier"
        val posterUrl = "$THUMB_BASE/${encodeArchivePathSegment(identifier)}"

        if (groupedByVideo.size == 1) {
            val ranked = effectiveFiles.sortedWith(
                compareByDescending<ParsedArchiveVideoFile> { it.priorityScore }
                    .thenByDescending { it.sizeBytes }
            )
            val primary = ranked.first()
            val backups = ranked.drop(1).map { it.url }.distinct().take(4)
            val runtimeMins = (primary.durationSeconds / 60.0).toInt().coerceAtLeast(0)

            val resolvedItem = EntertainmentMediaItem(
                id = compositeId,
                contentId = compositeId,
                originalTitle = title,
                displayTitle = title,
                titleLower = title.lowercase(Locale.ROOT),
                contentType = contentType.value,
                mediaForm = "standalone",
                country = inferCountryFromLanguage(lang),
                language = lang,
                releaseYear = year,
                genre = genre,
                subCategory = "Free Public Archive",
                durationMinutes = runtimeMins,
                posterUrl = posterUrl,
                backdropUrl = posterUrl,
                description = description,
                director = creator,
                rating = fallbackItem?.rating ?: 0.0,
                viewCount = fallbackItem?.viewCount ?: 0L,
                authorizedPlaybackSource = primary.url,
                backupPlaybackSources = backups,
                providerId = EntertainmentDomainHelpers.PROVIDER_INTERNET_ARCHIVE,
                downloadAllowed = true,
                seasonsCount = 0,
                episodesCount = 0,
                availabilityStatus = ContentAvailabilityStatus.AVAILABLE.value,
                reviewStatus = MediaReviewStatus.APPROVED.value,
                metadataSource = "internet_archive_public"
            )
            return ArchiveDetailResult(
                item = resolvedItem,
                releaseDate = dateStr,
                seasons = emptyList(),
                episodes = emptyList()
            )
        }

        // Multi-file item -> expose as episodic season with individually playable episodes
        val sortedGroups = groupedByVideo.entries
            .sortedBy { it.value.first().name.lowercase(Locale.ROOT) }
            .take(MAX_EPISODES)

        val seasonId = "ia_s1"
        val episodes = sortedGroups.mapIndexed { idx, (_, variants) ->
            val ranked = variants.sortedWith(
                compareByDescending<ParsedArchiveVideoFile> { it.priorityScore }
                    .thenByDescending { it.sizeBytes }
            )
            val primary = ranked.first()
            val backups = ranked.drop(1).map { it.url }.distinct().take(3)
            val epNum = idx + 1
            MediaEpisode(
                id = "ia_s1_e$epNum",
                seriesContentId = compositeId,
                seasonId = seasonId,
                seasonNumber = 1,
                episodeNumber = epNum,
                episodeTitle = primary.cleanTitle.ifBlank { "Episode $epNum" },
                durationMinutes = (primary.durationSeconds / 60.0).toInt().coerceAtLeast(0),
                thumbnailUrl = posterUrl,
                description = "",
                playbackUrl = primary.url,
                backupPlaybackSources = backups,
                availabilityStatus = ContentAvailabilityStatus.AVAILABLE.value
            )
        }
        val season = MediaSeason(
            id = seasonId,
            seriesContentId = compositeId,
            seasonNumber = 1,
            title = "Episodes (${episodes.size})",
            description = "Public archive playlist — all episodes stream directly in-app.",
            posterUrl = posterUrl,
            episodeCount = episodes.size
        )
        val firstEp = episodes.first()
        val resolvedItem = EntertainmentMediaItem(
            id = compositeId,
            contentId = compositeId,
            originalTitle = title,
            displayTitle = title,
            titleLower = title.lowercase(Locale.ROOT),
            contentType = contentType.value,
            mediaForm = "episodic",
            country = inferCountryFromLanguage(lang),
            language = lang,
            releaseYear = year,
            genre = genre,
            subCategory = "Free Public Archive",
            durationMinutes = firstEp.durationMinutes,
            posterUrl = posterUrl,
            backdropUrl = posterUrl,
            description = description,
            director = creator,
            rating = fallbackItem?.rating ?: 0.0,
            viewCount = fallbackItem?.viewCount ?: 0L,
            authorizedPlaybackSource = firstEp.playbackUrl,
            backupPlaybackSources = firstEp.backupPlaybackSources,
            providerId = EntertainmentDomainHelpers.PROVIDER_INTERNET_ARCHIVE,
            downloadAllowed = true,
            seasonsCount = 1,
            episodesCount = episodes.size,
            availabilityStatus = ContentAvailabilityStatus.AVAILABLE.value,
            reviewStatus = MediaReviewStatus.APPROVED.value,
            metadataSource = "internet_archive_public"
        )
        return ArchiveDetailResult(
            item = resolvedItem,
            releaseDate = dateStr,
            seasons = listOf(season),
            episodes = episodes
        )
    }

    internal fun isRestrictedOrNonOpenLicense(licenseUrl: String): Boolean {
        val clean = licenseUrl.trim().lowercase(Locale.ROOT)
        if (clean.isEmpty()) return false
        val restrictedMarkers = listOf(
            "rightsreserved",
            "all-rights-reserved",
            "in-copyright",
            "incopyright",
            "rightsstatements.org/page/inc",
            "rightsstatements.org/vocab/inc",
            "copyrighted",
            "proprietary",
            "noncommercial-only",
            "restricted"
        )
        return restrictedMarkers.any { clean.contains(it) }
    }

    internal fun isFamilySafeArchiveEntry(
        title: String,
        description: String,
        subjects: List<String>
    ): Boolean {
        val haystack = buildString {
            append(title.lowercase(Locale.ROOT))
            append(' ')
            append(description.take(400).lowercase(Locale.ROOT))
            append(' ')
            subjects.forEach {
                append(it.lowercase(Locale.ROOT))
                append(' ')
            }
        }
        return BLOCKED_KEYWORDS.none { keyword ->
            if (keyword.contains(' ')) {
                haystack.contains(keyword)
            } else {
                Regex("\\b${Regex.escape(keyword)}\\b").containsMatchIn(haystack)
            }
        }
    }

    internal fun encodeArchivePathSegment(segment: String): String =
        URLEncoder.encode(segment, "UTF-8").replace("+", "%20")

    private fun scoreVideoFormat(format: String, ext: String, lowerName: String): Int {
        val f = format.lowercase(Locale.ROOT)
        var score = 0
        when {
            f == "h.264" || f.contains("h.264 hd") -> score += 100
            f.contains("h.264 ia") -> score += 85
            f.contains("h.264") -> score += 80
            f.contains("mpeg4") && !f.contains("512kb") -> score += 70
            f.contains("512kb") -> score += 50
            f.contains("webm") -> score += 40
            f.contains("ogg") -> score += 20
        }
        when (ext) {
            "mp4" -> score += 30
            "m4v" -> score += 22
            "webm" -> score += 15
            "ogv" -> score += 5
        }
        if (lowerName.contains("_512kb")) score -= 10
        return score
    }

    private fun parseDurationSeconds(raw: String): Double {
        val clean = raw.trim()
        if (clean.isEmpty()) return 0.0
        clean.toDoubleOrNull()?.let { return it }
        val parts = clean.split(':').mapNotNull { it.trim().toDoubleOrNull() }
        return when (parts.size) {
            3 -> parts[0] * 3600.0 + parts[1] * 60.0 + parts[2]
            2 -> parts[0] * 60.0 + parts[1]
            else -> 0.0
        }
    }

    private fun firstString(obj: JSONObject, key: String): String {
        val value = obj.opt(key) ?: return ""
        return when (value) {
            is String -> value
            is JSONArray -> if (value.length() > 0) value.optString(0).orEmpty() else ""
            is Number -> value.toString()
            else -> ""
        }
    }

    private fun stringList(obj: JSONObject, key: String): List<String> {
        val value = obj.opt(key) ?: return emptyList()
        return when (value) {
            is String -> value.split(',', ';').map { it.trim() }.filter { it.isNotBlank() }
            is JSONArray -> buildList {
                for (i in 0 until value.length()) {
                    value.optString(i).trim().takeIf { it.isNotBlank() }?.let(::add)
                }
            }
            else -> emptyList()
        }
    }

    private fun extractYear(raw: String): Int {
        val match = Regex("(19\\d{2}|20\\d{2})").find(raw) ?: return 0
        return match.groupValues[1].toIntOrNull() ?: 0
    }

    private fun normalizeLanguage(raw: String): String = when (raw.lowercase(Locale.ROOT).trim()) {
        "eng", "en", "english" -> "English"
        "ben", "bn", "bengali", "bangla" -> "Bengali"
        "hin", "hi", "hindi" -> "Hindi"
        "jpn", "ja", "japanese" -> "Japanese"
        "kor", "ko", "korean" -> "Korean"
        "tur", "tr", "turkish" -> "Turkish"
        "tam", "ta", "tamil" -> "Tamil"
        "tel", "te", "telugu" -> "Telugu"
        "urd", "ur", "urdu" -> "Urdu"
        "ara", "ar", "arabic" -> "Arabic"
        "zho", "chi", "zh", "chinese" -> "Chinese"
        "fra", "fre", "fr", "french" -> "French"
        "spa", "es", "spanish" -> "Spanish"
        "deu", "ger", "de", "german" -> "German"
        "" -> "English"
        else -> raw.replaceFirstChar { it.uppercaseChar() }.take(24)
    }

    private fun inferCountryFromLanguage(lang: String): String = when (lang.lowercase(Locale.ROOT)) {
        "bengali" -> "BD"
        "hindi", "tamil", "telugu", "malayalam" -> "IN"
        "korean" -> "KR"
        "japanese" -> "JP"
        "turkish" -> "TR"
        "chinese" -> "CN"
        "urdu" -> "PK"
        else -> "International"
    }

    private fun deriveGenre(
        contentType: EntertainmentContentType,
        subjects: List<String>
    ): String {
        val known = listOf(
            "Animation", "Cartoon", "Comedy", "Drama", "Action", "Adventure",
            "Horror", "Sci-Fi", "Science Fiction", "Mystery", "Thriller",
            "Romance", "Documentary", "Western", "Crime", "Family", "Kids", "Fantasy"
        )
        val matched = subjects.firstNotNullOfOrNull { subj ->
            known.firstOrNull { k -> subj.contains(k, ignoreCase = true) }
        }
        return matched ?: when (contentType) {
            EntertainmentContentType.CARTOON -> "Animation"
            EntertainmentContentType.ANIME -> "Anime"
            EntertainmentContentType.SERIES -> "Classic TV"
            EntertainmentContentType.WEB_SERIES -> "Web Series"
            else -> "Classic Movie"
        }
    }

    internal fun clearCacheForTesting() {
        synchronized(searchCache) { searchCache.clear() }
        synchronized(detailCache) { detailCache.clear() }
    }
}
