package com.example.data.network

import android.util.Log
import com.example.BuildConfig
import com.example.data.model.ContentAvailabilityStatus
import com.example.data.model.EntertainmentContentType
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
import java.util.concurrent.TimeUnit

/**
 * Authorized TMDB v3 Metadata client for fetching real Movies, Cartoons, Web Series, and TV Series metadata
 * (posters, backdrops, synopsis, release dates, countries, languages, ratings, cast, crew, seasons, episodes,
 * similar items, and recommendations).
 *
 * Playback URLs are NEVER synthesized here — streaming sources are managed separately from metadata.
 */
object TmdbMetadataService {

    private const val TAG = "TmdbMetadataService"
    private const val BASE_URL = "https://api.themoviedb.org/3"
    private const val IMAGE_POSTER_BASE = "https://image.tmdb.org/t/p/w500"
    private const val IMAGE_BACKDROP_BASE = "https://image.tmdb.org/t/p/w1280"

    private const val CACHE_TTL_MS = 15 * 60_000L
    private const val MAX_CACHE_ENTRIES = 128
    private const val MAX_DETAIL_CACHE_ENTRIES = 64
    private const val RATE_LIMIT_COOLDOWN_MS = 30_000L
    const val TMDB_MAX_PAGE = 500

    @Volatile
    private var rateLimitUntilMs: Long = 0L

    private val searchCache = object : LinkedHashMap<String, CachedSearchEntry>(MAX_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedSearchEntry>?): Boolean =
            size > MAX_CACHE_ENTRIES
    }

    private val detailCache = object : LinkedHashMap<String, CachedDetailEntry>(MAX_DETAIL_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedDetailEntry>?): Boolean =
            size > MAX_DETAIL_CACHE_ENTRIES
    }

    private val seasonEpisodesCache = object : LinkedHashMap<String, CachedEpisodesEntry>(MAX_DETAIL_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedEpisodesEntry>?): Boolean =
            size > MAX_DETAIL_CACHE_ENTRIES
    }

    private data class CachedSearchEntry(
        val expiresAtMs: Long,
        val items: List<EntertainmentMediaItem>,
        val page: Int = 1,
        val totalPages: Int = 1,
        val totalResults: Int = items.size
    )

    private data class CachedDetailEntry(
        val expiresAtMs: Long,
        val result: TmdbDetailResult
    )

    private data class CachedEpisodesEntry(
        val expiresAtMs: Long,
        val episodes: List<MediaEpisode>
    )

    internal fun clearCacheForTesting() {
        synchronized(searchCache) { searchCache.clear() }
        synchronized(detailCache) { detailCache.clear() }
        synchronized(seasonEpisodesCache) { seasonEpisodesCache.clear() }
        rateLimitUntilMs = 0L
    }

    internal fun redactCredentials(raw: String): String =
        raw.replace(Regex("api_key=[^&\\s]+", RegexOption.IGNORE_CASE), "api_key=***")

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .applySafeNetworkPolicy(requireHttps = true)
            .build()
    }

    val MOVIE_GENRE_IDS: Map<String, Int> = mapOf(
        "action" to 28,
        "adventure" to 12,
        "animation" to 16,
        "comedy" to 35,
        "crime" to 80,
        "documentary" to 99,
        "drama" to 18,
        "family" to 10751,
        "fantasy" to 14,
        "history" to 36,
        "horror" to 27,
        "music" to 10402,
        "mystery" to 9648,
        "romance" to 10749,
        "science fiction" to 878,
        "sci-fi" to 878,
        "thriller" to 53,
        "war" to 10752,
        "western" to 37
    )

    val TV_GENRE_IDS: Map<String, Int> = mapOf(
        "action & adventure" to 10759,
        "action" to 10759,
        "adventure" to 10759,
        "animation" to 16,
        "comedy" to 35,
        "crime" to 80,
        "documentary" to 99,
        "drama" to 18,
        "family" to 10751,
        "kids" to 10762,
        "kids animation" to 10762,
        "mystery" to 9648,
        "news" to 10763,
        "reality" to 10764,
        "sci-fi & fantasy" to 10765,
        "sci-fi" to 10765,
        "science fiction" to 10765,
        "fantasy" to 10765,
        "soap" to 10766,
        "talk" to 10767,
        "war & politics" to 10768,
        "western" to 37
    )

    private val GENRE_ID_TO_NAME: Map<Int, String> = mapOf(
        28 to "Action",
        12 to "Adventure",
        16 to "Animation",
        35 to "Comedy",
        80 to "Crime",
        99 to "Documentary",
        18 to "Drama",
        10751 to "Family",
        14 to "Fantasy",
        36 to "History",
        27 to "Horror",
        10402 to "Music",
        9648 to "Mystery",
        10749 to "Romance",
        878 to "Science Fiction",
        10770 to "TV Movie",
        53 to "Thriller",
        10752 to "War",
        37 to "Western",
        10759 to "Action & Adventure",
        10762 to "Kids",
        10763 to "News",
        10764 to "Reality",
        10765 to "Sci-Fi & Fantasy",
        10766 to "Soap",
        10767 to "Talk",
        10768 to "War & Politics"
    )

    fun isConfigured(): Boolean {
        val key = BuildConfig.TMDB_API_KEY.trim()
        return key.isNotEmpty() && !key.equals("MY_TMDB_API_KEY", ignoreCase = true)
    }

    sealed interface TmdbLookupResult {
        data class Success(
            val items: List<EntertainmentMediaItem>,
            val page: Int = 1,
            val totalPages: Int = 1,
            val totalResults: Int = items.size
        ) : TmdbLookupResult {
            val effectiveMaxPage: Int get() = totalPages.coerceAtMost(TMDB_MAX_PAGE).coerceAtLeast(1)
            val hasMorePages: Boolean get() = page < effectiveMaxPage
        }
        data object ApiKeyMissing : TmdbLookupResult
        data class Error(val message: String) : TmdbLookupResult
    }

    data class TmdbDetailResult(
        val item: EntertainmentMediaItem? = null,
        val releaseDate: String = "",
        val runtimeMinutes: Int = 0,
        val seasonsCount: Int = 0,
        val trailerUrl: String = "",
        val crewMembers: List<String> = emptyList(),
        val seasons: List<MediaSeason> = emptyList(),
        val episodes: List<MediaEpisode> = emptyList(),
        val similarItems: List<EntertainmentMediaItem> = emptyList(),
        val recommendedItems: List<EntertainmentMediaItem> = emptyList(),
        val errorMessage: String? = null
    )

    data class MissingContentReport(
        val totalCatalogItems: Int = 0,
        val incompleteMetadataCount: Int = 0,
        val missingPosterCount: Int = 0,
        val missingRatingCount: Int = 0,
        val missingTrailerCount: Int = 0,
        val missingSourceCount: Int = 0,
        val missingAnimeCount: Int = 0,
        val tmdbConfigured: Boolean = false,
        val remoteTmdbMissingTitles: List<String> = emptyList(),
        val apiStatusMessage: String = ""
    )

    private fun isTvContentType(contentType: EntertainmentContentType): Boolean =
        contentType == EntertainmentContentType.SERIES ||
            contentType == EntertainmentContentType.WEB_SERIES ||
            contentType == EntertainmentContentType.ANIME

    suspend fun searchCatalogMetadata(
        query: String,
        contentType: EntertainmentContentType = EntertainmentContentType.MOVIE,
        page: Int = 1
    ): TmdbLookupResult = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext TmdbLookupResult.ApiKeyMissing
        }
        val apiKey = BuildConfig.TMDB_API_KEY.trim()
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) {
            return@withContext TmdbLookupResult.Success(emptyList())
        }

        val p = page.coerceAtLeast(1)
        val encoded = URLEncoder.encode(cleanQuery, "UTF-8")

        if (contentType == EntertainmentContentType.CARTOON) {
            val movieRes = executeSearchRequest(
                "$BASE_URL/search/movie?api_key=$apiKey&query=$encoded&page=$p&include_adult=false",
                EntertainmentContentType.CARTOON,
                isTv = false
            )
            val tvRes = executeSearchRequest(
                "$BASE_URL/search/tv?api_key=$apiKey&query=$encoded&page=$p&include_adult=false",
                EntertainmentContentType.CARTOON,
                isTv = true
            )
            val movieSuccess = movieRes as? TmdbLookupResult.Success
            val tvSuccess = tvRes as? TmdbLookupResult.Success
            val combined = (movieSuccess?.items.orEmpty() + tvSuccess?.items.orEmpty())
                .filter { item ->
                    item.genre.contains("Animation", ignoreCase = true) ||
                        item.genre.contains("Kids", ignoreCase = true)
                }
                .distinctBy { it.id }
            val maxPages = maxOf(movieSuccess?.totalPages ?: 1, tvSuccess?.totalPages ?: 1)
            val sumResults = (movieSuccess?.totalResults ?: 0) + (tvSuccess?.totalResults ?: 0)
            return@withContext if (combined.isNotEmpty() || (movieSuccess != null || tvSuccess != null)) {
                TmdbLookupResult.Success(
                    items = combined,
                    page = p,
                    totalPages = maxPages,
                    totalResults = sumResults
                )
            } else {
                when {
                    movieRes is TmdbLookupResult.Error && tvRes is TmdbLookupResult.Error -> movieRes
                    else -> TmdbLookupResult.Success(emptyList(), page = p, totalPages = 1, totalResults = 0)
                }
            }
        }

        val isTv = isTvContentType(contentType)
        val endpoint = if (isTv) "search/tv" else "search/movie"
        val url = "$BASE_URL/$endpoint?api_key=$apiKey&query=$encoded&page=$p&include_adult=false"
        executeSearchRequest(url, contentType, isTv)
    }

    suspend fun discoverPopularByType(
        contentType: EntertainmentContentType,
        page: Int = 1
    ): TmdbLookupResult = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext TmdbLookupResult.ApiKeyMissing
        }
        val apiKey = BuildConfig.TMDB_API_KEY.trim()
        val p = page.coerceAtLeast(1)
        val (url, isTv) = when (contentType) {
            EntertainmentContentType.SERIES -> "$BASE_URL/tv/popular?api_key=$apiKey&page=$p" to true
            EntertainmentContentType.WEB_SERIES -> "$BASE_URL/discover/tv?api_key=$apiKey&sort_by=popularity.desc&vote_count.gte=40&without_genres=16,10762,10763,10764,10767&page=$p" to true
            EntertainmentContentType.CARTOON -> "$BASE_URL/discover/movie?api_key=$apiKey&with_genres=16&sort_by=popularity.desc&page=$p" to false
            EntertainmentContentType.ANIME -> "$BASE_URL/discover/tv?api_key=$apiKey&with_genres=16&with_original_language=ja&sort_by=popularity.desc&page=$p" to true
            else -> "$BASE_URL/movie/popular?api_key=$apiKey&page=$p" to false
        }
        executeSearchRequest(url, contentType, isTv)
    }

    suspend fun fetchTrendingMovies(
        timeWindow: String = "day",
        page: Int = 1
    ): TmdbLookupResult = withContext(Dispatchers.IO) {
        if (!isConfigured()) return@withContext TmdbLookupResult.ApiKeyMissing
        val apiKey = BuildConfig.TMDB_API_KEY.trim()
        val p = page.coerceAtLeast(1)
        val window = if (timeWindow == "week") "week" else "day"
        val url = "$BASE_URL/trending/movie/$window?api_key=$apiKey&page=$p"
        executeSearchRequest(url, EntertainmentContentType.MOVIE, false)
    }

    suspend fun fetchTopRatedMovies(
        page: Int = 1
    ): TmdbLookupResult = withContext(Dispatchers.IO) {
        if (!isConfigured()) return@withContext TmdbLookupResult.ApiKeyMissing
        val apiKey = BuildConfig.TMDB_API_KEY.trim()
        val p = page.coerceAtLeast(1)
        val url = "$BASE_URL/movie/top_rated?api_key=$apiKey&page=$p"
        executeSearchRequest(url, EntertainmentContentType.MOVIE, false)
    }

    suspend fun fetchUpcomingMovies(
        page: Int = 1
    ): TmdbLookupResult = withContext(Dispatchers.IO) {
        if (!isConfigured()) return@withContext TmdbLookupResult.ApiKeyMissing
        val apiKey = BuildConfig.TMDB_API_KEY.trim()
        val p = page.coerceAtLeast(1)
        val url = "$BASE_URL/movie/upcoming?api_key=$apiKey&page=$p"
        executeSearchRequest(url, EntertainmentContentType.MOVIE, false)
    }

    suspend fun fetchNowPlayingMovies(
        page: Int = 1
    ): TmdbLookupResult = withContext(Dispatchers.IO) {
        if (!isConfigured()) return@withContext TmdbLookupResult.ApiKeyMissing
        val apiKey = BuildConfig.TMDB_API_KEY.trim()
        val p = page.coerceAtLeast(1)
        val url = "$BASE_URL/movie/now_playing?api_key=$apiKey&page=$p"
        executeSearchRequest(url, EntertainmentContentType.MOVIE, false)
    }

    suspend fun fetchTrendingTv(
        contentType: EntertainmentContentType = EntertainmentContentType.SERIES,
        timeWindow: String = "day",
        page: Int = 1
    ): TmdbLookupResult = withContext(Dispatchers.IO) {
        if (!isConfigured()) return@withContext TmdbLookupResult.ApiKeyMissing
        val apiKey = BuildConfig.TMDB_API_KEY.trim()
        val p = page.coerceAtLeast(1)
        val window = if (timeWindow == "week") "week" else "day"
        val url = "$BASE_URL/trending/tv/$window?api_key=$apiKey&page=$p"
        executeSearchRequest(url, contentType, true)
    }

    suspend fun fetchTopRatedTv(
        contentType: EntertainmentContentType = EntertainmentContentType.SERIES,
        page: Int = 1
    ): TmdbLookupResult = withContext(Dispatchers.IO) {
        if (!isConfigured()) return@withContext TmdbLookupResult.ApiKeyMissing
        val apiKey = BuildConfig.TMDB_API_KEY.trim()
        val p = page.coerceAtLeast(1)
        val url = "$BASE_URL/tv/top_rated?api_key=$apiKey&page=$p"
        executeSearchRequest(url, contentType, true)
    }

    suspend fun fetchOnTheAirTv(
        contentType: EntertainmentContentType = EntertainmentContentType.SERIES,
        page: Int = 1
    ): TmdbLookupResult = withContext(Dispatchers.IO) {
        if (!isConfigured()) return@withContext TmdbLookupResult.ApiKeyMissing
        val apiKey = BuildConfig.TMDB_API_KEY.trim()
        val p = page.coerceAtLeast(1)
        val url = "$BASE_URL/tv/on_the_air?api_key=$apiKey&page=$p"
        executeSearchRequest(url, contentType, true)
    }

    suspend fun fetchPopularAnimationTv(
        page: Int = 1
    ): TmdbLookupResult = withContext(Dispatchers.IO) {
        if (!isConfigured()) return@withContext TmdbLookupResult.ApiKeyMissing
        val apiKey = BuildConfig.TMDB_API_KEY.trim()
        val p = page.coerceAtLeast(1)
        val url = "$BASE_URL/discover/tv?api_key=$apiKey&with_genres=16&sort_by=popularity.desc&page=$p"
        executeSearchRequest(url, EntertainmentContentType.CARTOON, true)
    }

    suspend fun fetchTrendingCartoons(
        page: Int = 1
    ): TmdbLookupResult = withContext(Dispatchers.IO) {
        if (!isConfigured()) return@withContext TmdbLookupResult.ApiKeyMissing
        val apiKey = BuildConfig.TMDB_API_KEY.trim()
        val p = page.coerceAtLeast(1)
        val url = "$BASE_URL/discover/movie?api_key=$apiKey&with_genres=16&sort_by=popularity.desc&vote_count.gte=50&page=$p"
        executeSearchRequest(url, EntertainmentContentType.CARTOON, false)
    }

    suspend fun fetchCombinedAnimationPage(
        page: Int = 1
    ): TmdbLookupResult = withContext(Dispatchers.IO) {
        if (!isConfigured()) return@withContext TmdbLookupResult.ApiKeyMissing
        val p = page.coerceAtLeast(1)
        if (p > TMDB_MAX_PAGE) {
            return@withContext TmdbLookupResult.Success(emptyList(), page = p, totalPages = TMDB_MAX_PAGE, totalResults = 0)
        }
        val apiKey = BuildConfig.TMDB_API_KEY.trim()
        val movieUrl = "$BASE_URL/discover/movie?api_key=$apiKey&with_genres=16&sort_by=popularity.desc&include_adult=false&page=$p"
        val tvUrl = "$BASE_URL/discover/tv?api_key=$apiKey&with_genres=16&sort_by=popularity.desc&include_adult=false&page=$p"
        val movieRes = executeSearchRequest(movieUrl, EntertainmentContentType.CARTOON, isTv = false)
        val tvRes = executeSearchRequest(tvUrl, EntertainmentContentType.CARTOON, isTv = true)
        val mOk = movieRes as? TmdbLookupResult.Success
        val tOk = tvRes as? TmdbLookupResult.Success
        if (mOk == null && tOk == null) {
            return@withContext (movieRes as? TmdbLookupResult.Error)
                ?: (tvRes as? TmdbLookupResult.Error)
                ?: TmdbLookupResult.Error("Unable to load animation catalog.")
        }
        val mList = mOk?.items.orEmpty()
        val tList = tOk?.items.orEmpty()
        val interleaved = buildList {
            val maxLen = maxOf(mList.size, tList.size)
            for (i in 0 until maxLen) {
                if (i < mList.size) add(mList[i])
                if (i < tList.size) add(tList[i])
            }
        }.distinctBy { it.id }
        val maxPages = maxOf(mOk?.totalPages ?: 1, tOk?.totalPages ?: 1)
        val totalResults = (mOk?.totalResults ?: 0) + (tOk?.totalResults ?: 0)
        TmdbLookupResult.Success(
            items = interleaved,
            page = p,
            totalPages = maxPages,
            totalResults = totalResults
        )
    }

    suspend fun discoverFilteredMedia(
        contentType: EntertainmentContentType,
        filter: MediaFilter,
        page: Int = 1
    ): TmdbLookupResult = withContext(Dispatchers.IO) {
        if (!isConfigured()) return@withContext TmdbLookupResult.ApiKeyMissing
        val p = page.coerceAtLeast(1)
        if (p > TMDB_MAX_PAGE) {
            return@withContext TmdbLookupResult.Success(emptyList(), page = p, totalPages = TMDB_MAX_PAGE, totalResults = 0)
        }
        if (filter.searchQuery.isNotBlank()) {
            return@withContext searchCatalogMetadata(filter.searchQuery, contentType, p)
        }
        val apiKey = BuildConfig.TMDB_API_KEY.trim()
        val sub = filter.subCategory.trim().lowercase()

        // Direct curated endpoints when browsing without extra narrowing filters
        val hasExtraFilters = filter.country != "ALL" ||
            filter.language != "ALL" ||
            filter.genre != "ALL" ||
            filter.releaseYear > 0 ||
            filter.minRating > 0.0

        if (!hasExtraFilters) {
            when (sub) {
                "all" -> if (contentType == EntertainmentContentType.CARTOON && filter.mediaForm == "ALL") {
                    return@withContext fetchCombinedAnimationPage(page = p)
                }
                "trending movies" -> return@withContext fetchTrendingMovies(page = p)
                "popular movies" -> return@withContext discoverPopularByType(EntertainmentContentType.MOVIE, page = p)
                "top rated movies" -> return@withContext fetchTopRatedMovies(page = p)
                "upcoming movies" -> return@withContext fetchUpcomingMovies(page = p)
                "now playing movies", "latest releases" -> return@withContext if (contentType == EntertainmentContentType.MOVIE) fetchNowPlayingMovies(page = p) else fetchOnTheAirTv(contentType, page = p)
                "trending cartoons", "trending animation" -> return@withContext fetchTrendingCartoons(page = p)
                "popular animation" -> return@withContext discoverPopularByType(EntertainmentContentType.CARTOON, page = p)
                "cartoon series", "animated tv shows" -> return@withContext fetchPopularAnimationTv(page = p)
                "trending web series", "trending tv shows" -> return@withContext fetchTrendingTv(contentType, page = p)
                "popular tv shows" -> return@withContext discoverPopularByType(EntertainmentContentType.SERIES, page = p)
                "popular web series" -> return@withContext discoverPopularByType(EntertainmentContentType.WEB_SERIES, page = p)
                "top rated", "top rated series" -> return@withContext fetchTopRatedTv(contentType, page = p)
                "latest series" -> return@withContext fetchOnTheAirTv(contentType, page = p)
            }
        }

        var isTv = isTvContentType(contentType)
        if (contentType == EntertainmentContentType.CARTOON) {
            isTv = sub.contains("series") || sub.contains("kids") || sub.contains("tv show") || filter.mediaForm == "episodic"
        }

        val endpoint = if (isTv) "discover/tv" else "discover/movie"
        val genreIds = mutableListOf<Int>()
        val genreMap = if (isTv) TV_GENRE_IDS else MOVIE_GENRE_IDS

        if (contentType == EntertainmentContentType.CARTOON || contentType == EntertainmentContentType.ANIME) {
            genreIds += 16
        }
        if (filter.genre != "ALL") {
            genreMap[filter.genre.trim().lowercase()]?.let { if (it !in genreIds) genreIds += it }
        }
        // Also resolve genre if the section chip placed a genre or "* Series" name in subCategory
        if (sub.isNotEmpty() && sub != "all") {
            val cleanedSub = sub.removeSuffix(" series").removeSuffix(" movies").trim()
            genreMap[sub]?.let { if (it !in genreIds) genreIds += it }
                ?: genreMap[cleanedSub]?.let { if (it !in genreIds) genreIds += it }
        }
        if (sub == "kids animation" || sub == "kids") {
            val kidsId = if (isTv) 10762 else 10751
            if (kidsId !in genreIds) genreIds += kidsId
        }

        var originCountry = countryToIsoCode(filter.country)
        var origLang = languageToIsoCode(filter.language)

        when {
            contentType == EntertainmentContentType.ANIME || sub.contains("anime") -> {
                if (origLang.isEmpty()) origLang = "ja"
            }
            sub.contains("korean") -> {
                if (origLang.isEmpty()) origLang = "ko"
                if (originCountry.isEmpty()) originCountry = "KR"
            }
            sub.contains("turkish") -> {
                if (origLang.isEmpty()) origLang = "tr"
                if (originCountry.isEmpty()) originCountry = "TR"
            }
            sub.contains("indian") -> {
                if (originCountry.isEmpty()) originCountry = "IN"
            }
            sub.contains("bangladesh") -> {
                if (originCountry.isEmpty()) originCountry = "BD"
            }
        }

        val tmdbSort = when {
            sub == "top rated" || sub == "top rated series" || filter.sortOption == MediaSortOption.TOP_RATED -> "vote_average.desc"
            sub == "latest series" || sub == "latest releases" || filter.sortOption == MediaSortOption.YEAR_DESC || filter.sortOption == MediaSortOption.NEWEST ->
                if (isTv) "first_air_date.desc" else "primary_release_date.desc"
            filter.sortOption == MediaSortOption.TITLE_ASC -> if (isTv) "name.asc" else "original_title.asc"
            else -> "popularity.desc"
        }

        val hasRegionalFilter = originCountry.isNotEmpty() || origLang.isNotEmpty()
        val params = buildList {
            add("api_key=$apiKey")
            add("page=$p")
            add("include_adult=false")
            add("sort_by=$tmdbSort")
            if (genreIds.isNotEmpty()) {
                add("with_genres=${genreIds.distinct().joinToString(",")}")
            }
            if (contentType == EntertainmentContentType.WEB_SERIES && !genreIds.contains(16)) {
                add("without_genres=16,10762,10763,10764,10767")
            }
            if (originCountry.isNotEmpty()) {
                add("with_origin_country=$originCountry")
            }
            if (origLang.isNotEmpty()) {
                add("with_original_language=$origLang")
            }
            if (filter.releaseYear > 0) {
                if (isTv) add("first_air_date_year=${filter.releaseYear}")
                else add("primary_release_year=${filter.releaseYear}")
            }
            if (filter.minRating > 0.0) {
                add("vote_average.gte=${filter.minRating}")
            }
            if (tmdbSort == "vote_average.desc" && !hasRegionalFilter) {
                add("vote_count.gte=50")
            } else if (contentType == EntertainmentContentType.WEB_SERIES && !hasRegionalFilter && filter.releaseYear <= 0) {
                add("vote_count.gte=15")
            }
        }
        val url = "$BASE_URL/$endpoint?${params.joinToString("&")}"
        executeSearchRequest(url, contentType, isTv)
    }

    suspend fun fetchTitleDetails(
        tmdbId: Long,
        contentType: EntertainmentContentType,
        isTvOverride: Boolean? = null
    ): TmdbDetailResult = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext TmdbDetailResult(errorMessage = "TMDB_API_KEY is not configured in AI Studio Secrets.")
        }
        val apiKey = BuildConfig.TMDB_API_KEY.trim()
        val isTv = isTvOverride ?: isTvContentType(contentType)
        val idPrefix = when {
            contentType == EntertainmentContentType.CARTOON && isTv -> "cartoon_tv"
            contentType == EntertainmentContentType.ANIME && !isTv -> "anime_movie"
            else -> contentType.value
        }
        val compositeId = "tmdb_${idPrefix}_$tmdbId"
        val endpoint = if (isTv) "tv/$tmdbId" else "movie/$tmdbId"
        val url = "$BASE_URL/$endpoint?api_key=$apiKey&append_to_response=videos,credits,similar,recommendations&include_video_language=en,null,bn,hi,ja,ko,tr"

        val cacheKey = "${compositeId}_$isTv"
        val now = System.currentTimeMillis()
        synchronized(detailCache) {
            val cached = detailCache[cacheKey]
            if (cached != null && now < cached.expiresAtMs) {
                return@withContext cached.result
            }
        }
        if (now < rateLimitUntilMs) {
            return@withContext TmdbDetailResult(errorMessage = "TMDB rate limit cooldown active. Retry in a few seconds.")
        }

        runCatching {
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                if (response.code == 429) {
                    val retryAfterSec = response.header("Retry-After")?.toLongOrNull()?.coerceIn(5L, 120L) ?: 30L
                    rateLimitUntilMs = System.currentTimeMillis() + (retryAfterSec * 1000L)
                    com.example.playback.DeveloperDiagnosticsState.updateTmdbStatus(true, "Rate limited (HTTP 429)")
                    com.example.playback.DeveloperDiagnosticsState.recordFailedRequest(url, 429, "TMDB detail HTTP 429")
                    return@runCatching TmdbDetailResult(errorMessage = "TMDB rate limit reached (HTTP 429). Retry in ${retryAfterSec}s.")
                }
                if (!response.isSuccessful) {
                    com.example.playback.DeveloperDiagnosticsState.updateTmdbStatus(true, "Error (HTTP ${response.code})")
                    com.example.playback.DeveloperDiagnosticsState.recordFailedRequest(url, response.code, "TMDB detail HTTP ${response.code}")
                    return@runCatching TmdbDetailResult(errorMessage = "TMDB HTTP ${response.code}")
                }
                com.example.playback.DeveloperDiagnosticsState.updateTmdbStatus(true, "Reachable (HTTP ${response.code})")
                val root = JSONObject(response.body?.string().orEmpty())
                val title = (if (isTv) root.optString("name") else root.optString("title")).trim()
                val originalTitle = (if (isTv) root.optString("original_name") else root.optString("original_title")).trim()
                val dateStr = (if (isTv) root.optString("first_air_date") else root.optString("release_date")).trim()
                val year = dateStr.take(4).toIntOrNull() ?: 0
                val runtime = if (isTv) {
                    root.optJSONArray("episode_run_time")?.optInt(0, 0) ?: 0
                } else {
                    root.optInt("runtime", 0)
                }
                val seasonsCount = if (isTv) root.optInt("number_of_seasons", 0) else 0
                val episodesCount = if (isTv) root.optInt("number_of_episodes", 0) else 0
                val posterPath = root.optString("poster_path").takeIf { it.isNotBlank() && it != "null" }
                val backdropPath = root.optString("backdrop_path").takeIf { it.isNotBlank() && it != "null" }
                val genresArr = root.optJSONArray("genres")
                val genreNames = buildList {
                    if (genresArr != null) {
                        for (i in 0 until genresArr.length()) {
                            genresArr.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                }.joinToString(" / ")

                val countryName = extractCountry(root, isTv)

                // Cast and Crew
                val creditsObj = root.optJSONObject("credits")
                val castArr = creditsObj?.optJSONArray("cast")
                val castList = buildList {
                    if (castArr != null) {
                        for (i in 0 until minOf(castArr.length(), 14)) {
                            val obj = castArr.optJSONObject(i) ?: continue
                            val name = obj.optString("name").trim()
                            val character = obj.optString("character").trim()
                            if (name.isNotBlank()) {
                                add(if (character.isNotBlank()) "$name ($character)" else name)
                            }
                        }
                    }
                }
                val crewArr = creditsObj?.optJSONArray("crew")
                var directorName = ""
                val crewMembers = mutableListOf<String>()
                if (crewArr != null) {
                    for (i in 0 until crewArr.length()) {
                        val c = crewArr.optJSONObject(i) ?: continue
                        val job = c.optString("job").trim()
                        val name = c.optString("name").trim()
                        if (name.isBlank()) continue
                        if (directorName.isBlank() && (job.equals("Director", true) || job.equals("Executive Producer", true))) {
                            directorName = name
                        }
                        if (crewMembers.size < 8 && job.isNotBlank()) {
                            crewMembers.add("$name • $job")
                        }
                    }
                }
                if (directorName.isBlank() && isTv) {
                    val creators = root.optJSONArray("created_by")
                    if (creators != null && creators.length() > 0) {
                        directorName = creators.optJSONObject(0)?.optString("name").orEmpty().trim()
                    }
                }

                // Seasons & Season 1 Episodes
                val parsedSeasons = buildList {
                    if (isTv) {
                        val seasonsArr = root.optJSONArray("seasons")
                        if (seasonsArr != null) {
                            for (i in 0 until seasonsArr.length()) {
                                val sObj = seasonsArr.optJSONObject(i) ?: continue
                                val sNum = sObj.optInt("season_number", 0)
                                if (sNum <= 0) continue
                                val sPoster = sObj.optString("poster_path").takeIf { it.isNotBlank() && it != "null" }
                                add(
                                    MediaSeason(
                                        id = "tmdb_s$sNum",
                                        seriesContentId = compositeId,
                                        seasonNumber = sNum,
                                        title = sObj.optString("name").ifBlank { "Season $sNum" },
                                        description = sObj.optString("overview").trim(),
                                        posterUrl = sPoster?.let { "$IMAGE_POSTER_BASE$it" }.orEmpty(),
                                        episodeCount = sObj.optInt("episode_count", 0)
                                    )
                                )
                            }
                        }
                    }
                }

                val firstSeasonNum = parsedSeasons.firstOrNull()?.seasonNumber ?: 1
                val parsedEpisodes = if (isTv && parsedSeasons.isNotEmpty()) {
                    fetchTvSeasonEpisodesInternal(tmdbId, firstSeasonNum, compositeId, apiKey)
                } else {
                    emptyList()
                }

                // Similar & Recommendations
                val similarItems = parseMediaArray(root.optJSONObject("similar")?.optJSONArray("results"), contentType, isTv)
                val recommendedItems = parseMediaArray(root.optJSONObject("recommendations")?.optJSONArray("results"), contentType, isTv)

                var youtubeTrailerUrl = ""
                val videos = root.optJSONObject("videos")?.optJSONArray("results")
                if (videos != null) {
                    val candidates = buildList {
                        for (i in 0 until videos.length()) {
                            val v = videos.optJSONObject(i) ?: continue
                            if (!v.optString("site").equals("YouTube", true)) continue
                            val key = v.optString("key").trim()
                            if (key.isEmpty()) continue
                            val priority = when (v.optString("type").trim().lowercase()) {
                                "trailer" -> 4
                                "teaser" -> 3
                                "featurette" -> 2
                                "clip" -> 1
                                else -> 0
                            } + if (v.optBoolean("official", false)) 10 else 0
                            add(priority to "https://www.youtube.com/watch?v=$key")
                        }
                    }
                    youtubeTrailerUrl = candidates.maxByOrNull { it.first }?.second.orEmpty()
                }

                val item = EntertainmentMediaItem(
                    id = compositeId,
                    contentId = "tmdb_$tmdbId",
                    tmdbId = tmdbId,
                    originalTitle = originalTitle.ifBlank { title },
                    displayTitle = title,
                    titleLower = title.lowercase(),
                    contentType = contentType.value,
                    mediaForm = if (isTv) "episodic" else "standalone",
                    country = countryName,
                    language = mapIsoLanguage(root.optString("original_language")),
                    releaseYear = year,
                    genre = genreNames,
                    durationMinutes = runtime,
                    posterUrl = posterPath?.let { "$IMAGE_POSTER_BASE$it" }.orEmpty(),
                    backdropUrl = backdropPath?.let { "$IMAGE_BACKDROP_BASE$it" }.orEmpty(),
                    description = root.optString("overview").trim(),
                    cast = castList,
                    director = directorName,
                    rating = root.optDouble("vote_average", 0.0),
                    trailerUrl = youtubeTrailerUrl,
                    seasonsCount = seasonsCount,
                    episodesCount = episodesCount,
                    providerId = "tmdb_metadata_only",
                    downloadAllowed = false,
                    availabilityStatus = ContentAvailabilityStatus.SOURCE_MISSING.value,
                    reviewStatus = MediaReviewStatus.NEEDS_REVIEW.value,
                    metadataSource = "tmdb_v3"
                )
                val detailResult = TmdbDetailResult(
                    item = item,
                    releaseDate = dateStr,
                    runtimeMinutes = runtime,
                    seasonsCount = seasonsCount,
                    trailerUrl = youtubeTrailerUrl,
                    crewMembers = crewMembers.distinct(),
                    seasons = parsedSeasons,
                    episodes = parsedEpisodes,
                    similarItems = similarItems,
                    recommendedItems = recommendedItems
                )
                synchronized(detailCache) {
                    detailCache[cacheKey] = CachedDetailEntry(
                        expiresAtMs = System.currentTimeMillis() + CACHE_TTL_MS,
                        result = detailResult
                    )
                }
                detailResult
            }
        }.getOrElse { err ->
            val safeMsg = redactCredentials(err.localizedMessage ?: "Failed to query TMDB detail")
            Log.w(TAG, "TMDB detail fetch failed: $safeMsg")
            TmdbDetailResult(errorMessage = safeMsg)
        }
    }

    suspend fun fetchTvSeasonEpisodes(
        tmdbId: Long,
        seasonNumber: Int,
        seriesContentId: String
    ): List<MediaEpisode> = withContext(Dispatchers.IO) {
        if (!isConfigured()) return@withContext emptyList()
        fetchTvSeasonEpisodesInternal(tmdbId, seasonNumber, seriesContentId, BuildConfig.TMDB_API_KEY.trim())
    }

    private fun fetchTvSeasonEpisodesInternal(
        tmdbId: Long,
        seasonNumber: Int,
        seriesContentId: String,
        apiKey: String
    ): List<MediaEpisode> {
        val cacheKey = "${tmdbId}_$seasonNumber"
        val now = System.currentTimeMillis()
        synchronized(seasonEpisodesCache) {
            val cached = seasonEpisodesCache[cacheKey]
            if (cached != null && now < cached.expiresAtMs) {
                return cached.episodes
            }
        }
        if (now < rateLimitUntilMs) {
            return emptyList()
        }
        val url = "$BASE_URL/tv/$tmdbId/season/$seasonNumber?api_key=$apiKey"
        return runCatching {
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                if (response.code == 429) {
                    val retryAfterSec = response.header("Retry-After")?.toLongOrNull()?.coerceIn(5L, 120L) ?: 30L
                    rateLimitUntilMs = System.currentTimeMillis() + (retryAfterSec * 1000L)
                    com.example.playback.DeveloperDiagnosticsState.updateTmdbStatus(true, "Rate limited (HTTP 429)")
                    com.example.playback.DeveloperDiagnosticsState.recordFailedRequest(url, 429, "TMDB season HTTP 429")
                    return@use emptyList()
                }
                if (!response.isSuccessful) return@use emptyList()
                val root = JSONObject(response.body?.string().orEmpty())
                val epArr = root.optJSONArray("episodes") ?: return@use emptyList()
                val episodes = buildList {
                    for (i in 0 until epArr.length()) {
                        val obj = epArr.optJSONObject(i) ?: continue
                        val epNum = obj.optInt("episode_number", i + 1)
                        val stillPath = obj.optString("still_path").takeIf { it.isNotBlank() && it != "null" }
                        add(
                            MediaEpisode(
                                id = "tmdb_s${seasonNumber}_e$epNum",
                                seriesContentId = seriesContentId,
                                seasonId = "tmdb_s$seasonNumber",
                                seasonNumber = seasonNumber,
                                episodeNumber = epNum,
                                episodeTitle = obj.optString("name").ifBlank { "Episode $epNum" },
                                durationMinutes = obj.optInt("runtime", 0),
                                thumbnailUrl = stillPath?.let { "$IMAGE_POSTER_BASE$it" }.orEmpty(),
                                description = obj.optString("overview").trim(),
                                playbackUrl = "",
                                availabilityStatus = ContentAvailabilityStatus.SOURCE_MISSING.value
                            )
                        )
                    }
                }
                synchronized(seasonEpisodesCache) {
                    seasonEpisodesCache[cacheKey] = CachedEpisodesEntry(
                        expiresAtMs = System.currentTimeMillis() + CACHE_TTL_MS,
                        episodes = episodes
                    )
                }
                episodes
            }
        }.getOrDefault(emptyList())
    }

    suspend fun detectMissingCatalogContent(
        catalogItems: List<EntertainmentMediaItem>,
        probeRemoteTmdb: Boolean = false
    ): MissingContentReport {
        val missingPoster = catalogItems.count { it.posterUrl.isBlank() }
        val missingRating = catalogItems.count { it.rating <= 0.0 }
        val missingTrailer = catalogItems.count { it.trailerUrl.isBlank() }
        val missingSource = catalogItems.count {
            com.example.data.model.EntertainmentDomainHelpers.computeAvailability(it) == ContentAvailabilityStatus.SOURCE_MISSING
        }
        val incompleteMeta = catalogItems.count {
            it.posterUrl.isBlank() || it.description.isBlank() || it.releaseYear <= 0 || it.rating <= 0.0 || it.trailerUrl.isBlank()
        }
        val animeCount = catalogItems.count { it.contentType.equals(EntertainmentContentType.ANIME.value, ignoreCase = true) }

        if (!isConfigured()) {
            return MissingContentReport(
                totalCatalogItems = catalogItems.size,
                incompleteMetadataCount = incompleteMeta,
                missingPosterCount = missingPoster,
                missingRatingCount = missingRating,
                missingTrailerCount = missingTrailer,
                missingSourceCount = missingSource,
                missingAnimeCount = if (animeCount == 0) 1 else 0,
                tmdbConfigured = false,
                remoteTmdbMissingTitles = emptyList(),
                apiStatusMessage = "TMDB_API_KEY missing — add TMDB_API_KEY in AI Studio Secrets for remote TMDB discovery & metadata sync."
            )
        }

        if (!probeRemoteTmdb) {
            return MissingContentReport(
                totalCatalogItems = catalogItems.size,
                incompleteMetadataCount = incompleteMeta,
                missingPosterCount = missingPoster,
                missingRatingCount = missingRating,
                missingTrailerCount = missingTrailer,
                missingSourceCount = missingSource,
                missingAnimeCount = if (animeCount == 0) 1 else 0,
                tmdbConfigured = true,
                remoteTmdbMissingTitles = emptyList(),
                apiStatusMessage = "TMDB API Key configured. Tap 'Check Missing Content (TMDB)' to compare live popular titles."
            )
        }

        val existingTitlesLower = catalogItems.map { it.titleLower.ifBlank { it.displayTitle.lowercase() } }.toSet()
        val remoteMissing = mutableListOf<String>()
        var apiError: String? = null
        listOf(
            EntertainmentContentType.MOVIE,
            EntertainmentContentType.SERIES,
            EntertainmentContentType.ANIME
        ).forEach { type ->
            when (val res = discoverPopularByType(type, page = 1)) {
                is TmdbLookupResult.Success -> {
                    res.items.take(6).forEach { candidate ->
                        if (candidate.titleLower !in existingTitlesLower) {
                            remoteMissing.add("${type.label}: ${candidate.displayTitle} (${candidate.releaseYear})")
                        }
                    }
                }
                is TmdbLookupResult.Error -> apiError = res.message
                TmdbLookupResult.ApiKeyMissing -> {}
            }
        }
        return MissingContentReport(
            totalCatalogItems = catalogItems.size,
            incompleteMetadataCount = incompleteMeta,
            missingPosterCount = missingPoster,
            missingRatingCount = missingRating,
            missingTrailerCount = missingTrailer,
            missingSourceCount = missingSource,
            missingAnimeCount = if (animeCount == 0) 1 else 0,
            tmdbConfigured = true,
            remoteTmdbMissingTitles = remoteMissing.distinct(),
            apiStatusMessage = apiError ?: "Connected to TMDB v3 — found ${remoteMissing.size} popular title(s) not yet in catalog."
        )
    }

    private fun executeSearchRequest(
        url: String,
        contentType: EntertainmentContentType,
        isTv: Boolean
    ): TmdbLookupResult {
        val apiKey = BuildConfig.TMDB_API_KEY.trim()
        if (apiKey.isEmpty() || apiKey.equals("MY_TMDB_API_KEY", ignoreCase = true)) {
            return TmdbLookupResult.ApiKeyMissing
        }
        val cacheKey = "${contentType.value}|$isTv|${redactCredentials(url)}"
        val now = System.currentTimeMillis()
        synchronized(searchCache) {
            searchCache[cacheKey]?.let { entry ->
                if (now <= entry.expiresAtMs) {
                    return TmdbLookupResult.Success(
                        items = entry.items,
                        page = entry.page,
                        totalPages = entry.totalPages,
                        totalResults = entry.totalResults
                    )
                } else {
                    searchCache.remove(cacheKey)
                }
            }
        }
        if (now < rateLimitUntilMs) {
            val waitSec = ((rateLimitUntilMs - now) / 1000L).coerceAtLeast(1L)
            return TmdbLookupResult.Error("TMDB rate limit cooldown active. Please retry in ${waitSec}s.")
        }
        return runCatching {
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                if (response.code == 429) {
                    val retryAfterSec = response.header("Retry-After")?.toLongOrNull()?.coerceIn(5L, 120L) ?: 30L
                    rateLimitUntilMs = System.currentTimeMillis() + (retryAfterSec * 1000L)
                    com.example.playback.DeveloperDiagnosticsState.updateTmdbStatus(true, "Rate limited (HTTP 429)")
                    com.example.playback.DeveloperDiagnosticsState.recordFailedRequest(url, 429, "TMDB HTTP 429")
                    return@runCatching TmdbLookupResult.Error("TMDB rate limit exceeded (HTTP 429). Retry in ${retryAfterSec}s.")
                }
                if (!response.isSuccessful) {
                    com.example.playback.DeveloperDiagnosticsState.updateTmdbStatus(true, "Error (HTTP ${response.code})")
                    com.example.playback.DeveloperDiagnosticsState.recordFailedRequest(url, response.code, "TMDB HTTP ${response.code}")
                    return@runCatching TmdbLookupResult.Error("TMDB HTTP ${response.code}")
                }
                com.example.playback.DeveloperDiagnosticsState.updateTmdbStatus(true, "Reachable (HTTP ${response.code})")
                val body = response.body?.string().orEmpty()
                val root = JSONObject(body)
                val pageNum = root.optInt("page", 1).coerceAtLeast(1)
                val totalPages = root.optInt("total_pages", 1).coerceAtLeast(1)
                val totalResults = root.optInt("total_results", 0).coerceAtLeast(0)
                val results = root.optJSONArray("results")
                    ?: return@runCatching TmdbLookupResult.Success(emptyList(), page = pageNum, totalPages = totalPages, totalResults = totalResults)
                val parsed = parseMediaArray(results, contentType, isTv, maxItems = results.length())
                synchronized(searchCache) {
                    searchCache[cacheKey] = CachedSearchEntry(
                        expiresAtMs = System.currentTimeMillis() + CACHE_TTL_MS,
                        items = parsed,
                        page = pageNum,
                        totalPages = totalPages,
                        totalResults = maxOf(totalResults, parsed.size)
                    )
                }
                TmdbLookupResult.Success(
                    items = parsed,
                    page = pageNum,
                    totalPages = totalPages,
                    totalResults = maxOf(totalResults, parsed.size)
                )
            }
        }.getOrElse { err ->
            val safeMsg = redactCredentials(err.localizedMessage ?: "Failed to query TMDB")
            Log.w(TAG, "TMDB search failed: $safeMsg")
            com.example.playback.DeveloperDiagnosticsState.updateTmdbStatus(true, "Unreachable ($safeMsg)")
            com.example.playback.DeveloperDiagnosticsState.recordFailedRequest(url, null, safeMsg)
            TmdbLookupResult.Error(safeMsg)
        }
    }

    private fun parseMediaArray(
        results: JSONArray?,
        contentType: EntertainmentContentType,
        isTv: Boolean,
        maxItems: Int = 12
    ): List<EntertainmentMediaItem> {
        if (results == null) return emptyList()
        return buildList {
            for (i in 0 until minOf(results.length(), maxItems)) {
                val obj = results.optJSONObject(i) ?: continue
                val tmdbId = obj.optLong("id", 0L)
                if (tmdbId <= 0L) continue
                val title = (if (isTv) obj.optString("name") else obj.optString("title")).trim()
                val originalTitle = (if (isTv) obj.optString("original_name") else obj.optString("original_title")).trim()
                val dateStr = if (isTv) obj.optString("first_air_date") else obj.optString("release_date")
                val year = dateStr.take(4).toIntOrNull() ?: 0
                val posterPath = obj.optString("poster_path").takeIf { it.isNotBlank() && it != "null" }
                val backdropPath = obj.optString("backdrop_path").takeIf { it.isNotBlank() && it != "null" }
                val overview = obj.optString("overview").trim()
                val langCode = obj.optString("original_language").trim()
                val rating = obj.optDouble("vote_average", 0.0)
                val genreIdsArr = obj.optJSONArray("genre_ids")
                val genres = buildList {
                    if (genreIdsArr != null) {
                        for (g in 0 until genreIdsArr.length()) {
                            GENRE_ID_TO_NAME[genreIdsArr.optInt(g)]?.let(::add)
                        }
                    }
                }.joinToString(" / ")
                val originCountryArr = obj.optJSONArray("origin_country")
                val originCountry = if (originCountryArr != null && originCountryArr.length() > 0) {
                    originCountryArr.optString(0).trim()
                } else ""

                if (title.isNotBlank()) {
                    val idPrefix = when {
                        contentType == EntertainmentContentType.CARTOON && isTv -> "cartoon_tv"
                        contentType == EntertainmentContentType.ANIME && !isTv -> "anime_movie"
                        else -> contentType.value
                    }
                    add(
                        EntertainmentMediaItem(
                            id = "tmdb_${idPrefix}_$tmdbId",
                            contentId = "tmdb_$tmdbId",
                            tmdbId = tmdbId,
                            originalTitle = originalTitle.ifBlank { title },
                            displayTitle = title,
                            titleLower = title.lowercase(),
                            contentType = contentType.value,
                            mediaForm = if (isTv) "episodic" else "standalone",
                            country = originCountry,
                            language = mapIsoLanguage(langCode),
                            releaseYear = year,
                            genre = genres,
                            posterUrl = posterPath?.let { "$IMAGE_POSTER_BASE$it" }.orEmpty(),
                            backdropUrl = backdropPath?.let { "$IMAGE_BACKDROP_BASE$it" }.orEmpty(),
                            description = overview,
                            rating = rating,
                            providerId = "tmdb_metadata_only",
                            downloadAllowed = false,
                            availabilityStatus = ContentAvailabilityStatus.SOURCE_MISSING.value,
                            reviewStatus = MediaReviewStatus.NEEDS_REVIEW.value,
                            metadataSource = "tmdb_v3"
                        )
                    )
                }
            }
        }
    }

    private fun extractCountry(root: JSONObject, isTv: Boolean): String {
        val prodCountries = root.optJSONArray("production_countries")
        if (prodCountries != null && prodCountries.length() > 0) {
            val first = prodCountries.optJSONObject(0)
            val name = first?.optString("name").orEmpty().trim()
            val iso = first?.optString("iso_3166_1").orEmpty().trim()
            if (name.isNotBlank()) return name
            if (iso.isNotBlank()) return iso
        }
        if (isTv) {
            val origin = root.optJSONArray("origin_country")
            if (origin != null && origin.length() > 0) {
                return origin.optString(0).trim()
            }
        }
        return ""
    }

    fun mapIsoLanguage(code: String): String = when (code.lowercase()) {
        "bn" -> "Bengali"
        "hi" -> "Hindi"
        "en" -> "English"
        "ta" -> "Tamil"
        "te" -> "Telugu"
        "ml" -> "Malayalam"
        "kn" -> "Kannada"
        "ko" -> "Korean"
        "zh" -> "Chinese"
        "ja" -> "Japanese"
        "tr" -> "Turkish"
        "ar" -> "Arabic"
        "ur" -> "Urdu"
        "es" -> "Spanish"
        "fr" -> "French"
        "de" -> "German"
        else -> code.uppercase()
    }

    fun languageToIsoCode(lang: String): String = when (lang.trim().lowercase()) {
        "all", "" -> ""
        "bengali" -> "bn"
        "hindi" -> "hi"
        "english" -> "en"
        "tamil" -> "ta"
        "telugu" -> "te"
        "malayalam" -> "ml"
        "kannada" -> "kn"
        "korean" -> "ko"
        "chinese" -> "zh"
        "japanese" -> "ja"
        "turkish" -> "tr"
        "arabic" -> "ar"
        "urdu" -> "ur"
        "spanish" -> "es"
        "french" -> "fr"
        "german" -> "de"
        else -> lang.trim().lowercase().take(2)
    }

    fun countryToIsoCode(country: String): String = when (country.trim().lowercase()) {
        "all", "" -> ""
        "bangladesh", "bd" -> "BD"
        "india", "in" -> "IN"
        "united states", "usa", "us" -> "US"
        "united kingdom", "uk", "gb" -> "GB"
        "south korea", "korea", "kr" -> "KR"
        "turkey", "türkiye", "tr" -> "TR"
        "japan", "jp" -> "JP"
        "china", "cn" -> "CN"
        "pakistan", "pk" -> "PK"
        "canada", "ca" -> "CA"
        "australia", "au" -> "AU"
        "france", "fr" -> "FR"
        "germany", "de" -> "DE"
        "spain", "es" -> "ES"
        "italy", "it" -> "IT"
        "thailand", "th" -> "TH"
        "indonesia", "id" -> "ID"
        "philippines", "ph" -> "PH"
        "malaysia", "my" -> "MY"
        "nepal", "np" -> "NP"
        "sri lanka", "lk" -> "LK"
        "egypt", "eg" -> "EG"
        "saudi arabia", "sa" -> "SA"
        "uae", "united arab emirates", "ae" -> "AE"
        "iran", "ir" -> "IR"
        "russia", "ru" -> "RU"
        "brazil", "br" -> "BR"
        "mexico", "mx" -> "MX"
        "argentina", "ar" -> "AR"
        "sweden", "se" -> "SE"
        "norway", "no" -> "NO"
        "denmark", "dk" -> "DK"
        "netherlands", "nl" -> "NL"
        "poland", "pl" -> "PL"
        "taiwan", "tw" -> "TW"
        "hong kong", "hk" -> "HK"
        "vietnam", "vn" -> "VN"
        "nigeria", "ng" -> "NG"
        "south africa", "za" -> "ZA"
        else -> if (country.trim().length == 2) country.trim().uppercase() else ""
    }
}
