package com.example.data.repository

import com.example.data.model.Channel
import com.example.data.model.ChannelStatus
import com.google.firebase.firestore.DocumentSnapshot

/**
 * Strict 8-tier stream verification filter plus ALL.
 * Never classifies HTTP-200-only or untested metadata as VERIFIED_WORKING.
 */
enum class ChannelStatusFilter(
    val key: String,
    val label: String,
    val shortLabel: String
) {
    ALL("all", "All Channels", "All"),
    VERIFIED_WORKING("verified_working", "VERIFIED WORKING", "Verified"),
    METADATA_ONLY("metadata_only", "METADATA ONLY", "Metadata Only"),
    PENDING_VERIFICATION("pending_verification", "PENDING VERIFICATION", "Pending"),
    AUTHORIZATION_REQUIRED("auth_required", "AUTHORIZATION REQUIRED", "Auth Req"),
    GEO_RESTRICTED("geo_restricted", "GEO RESTRICTED", "Geo Blocked"),
    BROKEN_UNAVAILABLE("broken_unavailable", "BROKEN / UNAVAILABLE", "Broken"),
    OFFICIAL_YOUTUBE_LIVE("official_youtube_live", "OFFICIAL YOUTUBE LIVE", "YouTube Live"),
    VOD_OFFLINE("vod_offline", "VOD / OFFLINE", "VOD / Offline");

    fun matches(channel: Channel): Boolean = when (this) {
        ALL -> true
        VERIFIED_WORKING -> channel.advancedStatusLabel() == "VERIFIED WORKING"
        METADATA_ONLY -> channel.advancedStatusLabel() == "METADATA ONLY"
        PENDING_VERIFICATION -> channel.advancedStatusLabel() == "PENDING VERIFICATION"
        AUTHORIZATION_REQUIRED -> channel.advancedStatusLabel() == "AUTHORIZATION REQUIRED"
        GEO_RESTRICTED -> channel.advancedStatusLabel() == "GEO RESTRICTED"
        BROKEN_UNAVAILABLE -> channel.advancedStatusLabel() == "BROKEN / UNAVAILABLE"
        OFFICIAL_YOUTUBE_LIVE -> channel.advancedStatusLabel() == "OFFICIAL YOUTUBE LIVE"
        VOD_OFFLINE -> channel.advancedStatusLabel() == "VOD / OFFLINE"
    }

    /**
     * Exact Firestore single-field equality filter when expressible server-side.
     * Null means the status combines multiple fields or negative conditions and is refined client-side
     * after fetching the server-indexed page (reported honestly via clientRefinementNote).
     */
    fun toFirestoreStatusEquals(): String? = when (this) {
        ALL -> null
        VERIFIED_WORKING -> ChannelStatus.ACTIVE.value
        OFFICIAL_YOUTUBE_LIVE -> ChannelStatus.ACTIVE.value
        AUTHORIZATION_REQUIRED -> ChannelStatus.AUTH_REQUIRED.value
        BROKEN_UNAVAILABLE -> ChannelStatus.BROKEN.value
        METADATA_ONLY -> ChannelStatus.PENDING_STREAM.value
        PENDING_VERIFICATION -> null
        GEO_RESTRICTED -> null
        VOD_OFFLINE -> null
    }

    fun toFirestoreHealthEquals(): String? = when (this) {
        METADATA_ONLY -> "metadata_only"
        GEO_RESTRICTED -> "region_restricted"
        VOD_OFFLINE -> "vod_offline"
        else -> null
    }

    val requiresClientRefinement: Boolean
        get() = when (this) {
            ALL, AUTHORIZATION_REQUIRED, GEO_RESTRICTED, VOD_OFFLINE -> false
            VERIFIED_WORKING, METADATA_ONLY, PENDING_VERIFICATION, BROKEN_UNAVAILABLE, OFFICIAL_YOUTUBE_LIVE -> true
        }
}

/**
 * Specification for the 20 requested global categories with honest Firestore mapping.
 * Firestore stores normalized category names (e.g., "Sports TV", "News TV"); sub-genres like
 * "Football" or "Cricket" query the normalized parent category server-side and refine by keyword.
 */
data class ExplorerCategorySpec(
    val displayName: String,
    val bengaliName: String,
    val firestoreCategory: String,
    val iconKey: String,
    val accentHex: String,
    val keywordRefinements: List<String> = emptyList(),
    val alternateCategories: List<String> = emptyList(),
    val matchAllCategoriesWhenKeywordRefined: Boolean = false
) {
    val usesKeywordRefinement: Boolean get() = keywordRefinements.isNotEmpty()
    val allNormalizedCategories: List<String>
        get() = (listOf(firestoreCategory, displayName) + alternateCategories).distinct()
}

object ExplorerCatalogSpecs {
    const val DEFAULT_PAGE_SIZE = 50L
    const val LARGE_PAGE_SIZE = 100L

    val requested20Categories: List<ExplorerCategorySpec> = listOf(
        ExplorerCategorySpec("News", "নিউজ", "News TV", "news", "#EF4444"),
        ExplorerCategorySpec("Sports", "স্পোর্টস", "Sports TV", "sports", "#10B981"),
        ExplorerCategorySpec(
            "Football", "ফুটবল", "Sports TV", "sports", "#047857",
            keywordRefinements = listOf("football", "soccer", "liga", "premier", "uefa", "fifa", "futbol", "calcio")
        ),
        ExplorerCategorySpec(
            "Cricket", "ক্রিকেট", "Sports TV", "sports", "#059669",
            keywordRefinements = listOf("cricket", "ipl", "bpl", "icc", "willow", "t sports", "star sports", "sony ten")
        ),
        ExplorerCategorySpec("Entertainment", "বিনোদন", "Entertainment TV", "entertainment", "#8B5CF6"),
        ExplorerCategorySpec("Movies", "মুভিজ", "Movie TV", "movies", "#F59E0B"),
        ExplorerCategorySpec("Music", "মিউজিক", "Music TV", "music", "#EC4899"),
        ExplorerCategorySpec(
            "Kids", "কিডস", "Kids TV", "kids", "#38BDF8",
            alternateCategories = listOf("Cartoon TV")
        ),
        ExplorerCategorySpec("Documentary", "ডকুমেন্টারি", "Documentary TV", "documentary", "#14B8A6"),
        ExplorerCategorySpec("Education", "শিক্ষামূলক", "Educational TV", "educational", "#4F46E5"),
        ExplorerCategorySpec("Religious", "ধর্মীয়", "Religious TV", "religious", "#22C55E"),
        ExplorerCategorySpec("Government", "সরকারি", "Government TV", "government", "#0284C7"),
        ExplorerCategorySpec("Public Broadcasting", "পাবলিক ব্রডকাস্টিং", "National TV", "national", "#1D4ED8"),
        ExplorerCategorySpec(
            "International", "আন্তর্জাতিক", "International TV", "international", "#3B82F6",
            keywordRefinements = listOf("international", "world", "global", "al jazeera", "dw ", "france 24", "trt world", "nhk world", "euronews", "cgtn", "bbc world", "cnn"),
            alternateCategories = listOf("News TV", "Documentary TV", "Cultural TV"),
            matchAllCategoriesWhenKeywordRefined = true
        ),
        ExplorerCategorySpec("Lifestyle", "লাইফস্টাইল", "Lifestyle TV", "lifestyle", "#F43F5E"),
        ExplorerCategorySpec("Business", "বিজনেস", "Business TV", "business", "#0D9488"),
        ExplorerCategorySpec(
            "Science", "বিজ্ঞান", "Educational TV", "science", "#6366F1",
            keywordRefinements = listOf("science", "nasa", "space", "discovery", "nature", "bio", "med", "health")
        ),
        ExplorerCategorySpec(
            "Technology", "প্রযুক্তি", "Educational TV", "technology", "#2563EB",
            keywordRefinements = listOf("tech", "digital", "cyber", "ai", "computer", "gaming", "esport")
        ),
        ExplorerCategorySpec(
            "Travel", "ভ্রমণ", "Lifestyle TV", "travel", "#0284C7",
            keywordRefinements = listOf("travel", "tour", "explore", "adventure", "world", "food")
        ),
        ExplorerCategorySpec(
            "Weather", "আবহাওয়া", "News TV", "news", "#0EA5E9",
            keywordRefinements = listOf("weather", "meteo", "climate", "storm", "forecast")
        )
    )

    fun findCategorySpec(name: String): ExplorerCategorySpec? {
        val clean = name.trim()
        return requested20Categories.firstOrNull {
            it.displayName.equals(clean, ignoreCase = true) ||
                it.firestoreCategory.equals(clean, ignoreCase = true)
        }
    }
}

data class ChannelExplorerFilter(
    val nameQuery: String = "",
    val countryCode: String = "",
    val category: String = "",
    val language: String = "",
    val playbackType: String = "All",
    val accessType: String = "All",
    val statusFilter: ChannelStatusFilter = ChannelStatusFilter.ALL,
    val liveOnly: Boolean = false
) {
    val cleanQuery: String get() = nameQuery.trim().lowercase()
    val cleanCountryCode: String get() = countryCode.trim().uppercase().takeIf { it != "ALL" }.orEmpty()
    val cleanCategory: String get() = category.trim().takeIf { !it.equals("All", ignoreCase = true) }.orEmpty()
    val cleanLanguage: String get() = language.trim().takeIf { !it.equals("All", ignoreCase = true) }.orEmpty()

    val isUnfiltered: Boolean
        get() = cleanQuery.isEmpty() &&
            cleanCountryCode.isEmpty() &&
            cleanCategory.isEmpty() &&
            cleanLanguage.isEmpty() &&
            playbackType == "All" &&
            accessType == "All" &&
            statusFilter == ChannelStatusFilter.ALL &&
            !liveOnly

    fun cacheKey(pageSize: Long): String = buildString {
        append("q=").append(cleanQuery)
        append("|cc=").append(cleanCountryCode)
        append("|cat=").append(cleanCategory.lowercase())
        append("|lang=").append(cleanLanguage.lowercase())
        append("|pb=").append(playbackType)
        append("|ac=").append(accessType)
        append("|st=").append(statusFilter.key)
        append("|lv=").append(liveOnly)
        append("|sz=").append(pageSize)
    }

    /**
     * Honest note explaining if Firestore's native query capabilities require client-side refinement
     * on top of server-indexed pages.
     */
    fun buildClientRefinementNote(): String? {
        val notes = mutableListOf<String>()
        if (cleanQuery.isNotEmpty()) {
            notes += "prefix search on nameLower (Firestore cannot run arbitrary substring contains server-side)"
        }
        val catSpec = if (cleanCategory.isNotEmpty()) ExplorerCatalogSpecs.findCategorySpec(cleanCategory) else null
        if (catSpec != null && catSpec.usesKeywordRefinement && !catSpec.firestoreCategory.equals(cleanCategory, ignoreCase = true)) {
            notes += "'${catSpec.displayName}' queries '${catSpec.firestoreCategory}' server-side + keyword filter"
        }
        if (playbackType != "All") {
            notes += "playback type '$playbackType' refined per loaded page"
        }
        if (accessType != "All") {
            notes += "access type '$accessType' refined per loaded page"
        }
        if (statusFilter.requiresClientRefinement) {
            notes += "status '${statusFilter.label}' strictly verified per loaded page"
        }
        return notes.takeIf { it.isNotEmpty() }?.joinToString(" • ")
    }
}

data class CountryChannelStats(
    val countryCode: String,
    val totalCount: Long = 0L,
    val verifiedWorkingCount: Long = 0L,
    val pendingVerificationCount: Long = 0L,
    val metadataOnlyCount: Long = 0L,
    val fromServerAggregation: Boolean = false
)

data class ChannelPageResult(
    val items: List<Channel> = emptyList(),
    val lastCursor: DocumentSnapshot? = null,
    val localOffsetCursor: Int = 0,
    val hasMore: Boolean = false,
    val fromServer: Boolean = true,
    val remoteExhausted: Boolean = false,
    val totalMatchingLocal: Int? = null,
    val clientRefinementNote: String? = null,
    val errorMessage: String? = null
)

data class ChannelExplorerUiState(
    val filter: ChannelExplorerFilter = ChannelExplorerFilter(),
    val items: List<Channel> = emptyList(),
    val lastCursor: DocumentSnapshot? = null,
    val localOffsetCursor: Int = 0,
    val remoteExhausted: Boolean = false,
    val hasMore: Boolean = true,
    val isLoadingInitial: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isRefreshing: Boolean = false,
    val totalServerRecords: Long = 0L,
    val loadedCount: Int = 0,
    val fromServer: Boolean = false,
    val clientRefinementNote: String? = null,
    val errorMessage: String? = null,
    val pageSize: Long = ExplorerCatalogSpecs.DEFAULT_PAGE_SIZE
)

/**
 * Lightweight in-memory LRU cache with TTL to avoid duplicate Firestore reads
 * when switching back and forth between the same countries/categories/filters.
 */
class ChannelPageCache(
    private val maxEntries: Int = 20,
    private val ttlMs: Long = 60_000L,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private data class CachedEntry(
        val value: ChannelPageResult,
        val storedAtMs: Long
    )

    private val map = object : LinkedHashMap<String, CachedEntry>(maxEntries + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedEntry>?): Boolean =
            size > maxEntries
    }

    @Synchronized
    fun get(key: String): ChannelPageResult? {
        val entry = map[key] ?: return null
        if (clockMs() - entry.storedAtMs > ttlMs) {
            map.remove(key)
            return null
        }
        return entry.value
    }

    @Synchronized
    fun put(key: String, value: ChannelPageResult) {
        map[key] = CachedEntry(value, clockMs())
    }

    @Synchronized
    fun invalidate(key: String) {
        map.remove(key)
    }

    @Synchronized
    fun clear() {
        map.clear()
    }

    @Synchronized
    fun size(): Int = map.size

    @Synchronized
    fun findChannel(channelId: String): Channel? {
        val now = clockMs()
        return map.values
            .asSequence()
            .filter { now - it.storedAtMs <= ttlMs }
            .flatMap { it.value.items.asSequence() }
            .firstOrNull { it.id == channelId }
    }
}

/**
 * Shared filter matcher + deterministic local baseline paginator.
 * Used ONLY when Firestore is unavailable (e.g. Guest mode, offline, or unit tests).
 * Always sets `fromServer = false` so the UI labels results honestly.
 */
object LocalCatalogPaginator {

    fun matchesClientFilter(channel: Channel, filter: ChannelExplorerFilter): Boolean {
        val matchCountry = filter.cleanCountryCode.isEmpty() ||
            channel.countryCode.equals(filter.cleanCountryCode, ignoreCase = true)

        val matchCategory = if (filter.cleanCategory.isEmpty()) {
            true
        } else {
            val spec = ExplorerCatalogSpecs.findCategorySpec(filter.cleanCategory)
            if (spec != null && spec.usesKeywordRefinement && !spec.firestoreCategory.equals(filter.cleanCategory, ignoreCase = true)) {
                val directMatch = spec.matchAllCategoriesWhenKeywordRefined && (
                    channel.category.equals(spec.firestoreCategory, ignoreCase = true) ||
                        channel.category.equals(spec.displayName, ignoreCase = true)
                    )
                val parentOk = channel.category.equals(spec.firestoreCategory, ignoreCase = true) ||
                    channel.category.equals(spec.displayName, ignoreCase = true) ||
                    spec.alternateCategories.any { channel.category.equals(it, ignoreCase = true) }
                val hay = "${channel.name} ${channel.description} ${channel.category}".lowercase()
                directMatch || (parentOk && spec.keywordRefinements.any { hay.contains(it) })
            } else if (spec != null) {
                spec.allNormalizedCategories.any { channel.category.equals(it, ignoreCase = true) }
            } else {
                channel.category.equals(filter.cleanCategory, ignoreCase = true)
            }
        }

        val matchLanguage = filter.cleanLanguage.isEmpty() ||
            channel.language.equals(filter.cleanLanguage, ignoreCase = true)

        val matchPlayback = when (filter.playbackType) {
            "Direct Stream (HLS)" -> !channel.isYouTubeEmbed && channel.streamUrl.isNotBlank()
            "YouTube Live" -> channel.isYouTubeEmbed
            "Directory Only" -> channel.isDirectoryOnly
            else -> true
        }

        val matchAccess = when (filter.accessType) {
            "Verified Live" -> channel.advancedStatusLabel() == "VERIFIED WORKING"
            "Free Channels" -> channel.isLivePlayable && !channel.isPaid
            "Paid / Subscription" -> channel.isPaid || channel.isAuthRequired || channel.isHttp403
            else -> true
        }

        val matchStatus = filter.statusFilter.matches(channel) && (!filter.liveOnly || channel.isLivePlayable)

        val q = filter.cleanQuery
        val matchingCodes = if (q.isNotEmpty()) com.example.data.seed.WorldCountriesCatalog.findCountryCodesMatchingQuery(q) else emptySet()
        val matchQuery = q.isEmpty() ||
            channel.name.contains(q, ignoreCase = true) ||
            channel.countryName.contains(q, ignoreCase = true) ||
            channel.countryCode.contains(q, ignoreCase = true) ||
            channel.category.contains(q, ignoreCase = true) ||
            channel.language.contains(q, ignoreCase = true) ||
            channel.networkType.contains(q, ignoreCase = true) ||
            (matchingCodes.isNotEmpty() && channel.countryCode.uppercase() in matchingCodes)

        return matchCountry && matchCategory && matchLanguage &&
            matchPlayback && matchAccess && matchStatus && matchQuery
    }

    fun fetchPage(
        source: List<Channel>,
        filter: ChannelExplorerFilter,
        offset: Int = 0,
        pageSize: Int = ExplorerCatalogSpecs.DEFAULT_PAGE_SIZE.toInt()
    ): ChannelPageResult {
        val safeOffset = offset.coerceAtLeast(0)
        val safeSize = pageSize.coerceIn(10, 250)
        val filtered = source
            .asSequence()
            .filter { matchesClientFilter(it, filter) }
            .sortedWith(
                compareByDescending<Channel> { it.advancedStatusLabel() == "VERIFIED WORKING" }
                    .thenByDescending { it.isLivePlayable }
                    .thenBy { it.name.lowercase() }
            )
            .toList()
        val end = (safeOffset + safeSize).coerceAtMost(filtered.size)
        val slice = if (safeOffset >= filtered.size) emptyList() else filtered.subList(safeOffset, end)
        return ChannelPageResult(
            items = slice,
            lastCursor = null,
            localOffsetCursor = end,
            hasMore = end < filtered.size,
            fromServer = false,
            totalMatchingLocal = filtered.size,
            clientRefinementNote = filter.buildClientRefinementNote()
        )
    }
}
