package com.example.data.seed

import android.content.Context
import android.util.Log
import com.example.data.model.Channel
import com.example.data.model.ChannelStatus
import com.example.data.model.PlaybackMethod
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Loads the bundled real free-to-air global catalog from `assets/iptv_global_live_catalog.tsv.gz`
 * (generated from the public iptv-org directory; open, non-NSFW channels with real http(s) streams).
 *
 * Every entry is marked with `healthStatus = "unknown"` and `streamVerified = false` so the UI
 * honestly distinguishes untested bundled directory feeds from audited/verified broadcasts.
 */
object BundledCatalogAssetLoader {

    const val ASSET_FILE_NAME = "iptv_global_live_catalog.tsv.gz"
    const val EXPANSION_ASSET_FILE_NAME = "iptv_global_directory_expansion.tsv.gz"
    private const val TAG = "BundledCatalogLoader"

    @Volatile
    private var cachedChannels: List<Channel>? = null

    @Volatile
    private var cachedExpansionChannels: List<Channel>? = null

    private fun openAssetStream(context: Context, fileName: String): InputStream? {
        runCatching { return context.assets.open(fileName) }
        val localCandidates = listOf(
            java.io.File("src/main/assets/$fileName"),
            java.io.File("app/src/main/assets/$fileName")
        )
        return localCandidates.firstOrNull { it.exists() && it.isFile }?.inputStream()
    }

    suspend fun loadGlobalCatalog(
        context: Context,
        maxTotal: Int = Int.MAX_VALUE
    ): List<Channel> = withContext(Dispatchers.IO) {
        val full = cachedChannels ?: synchronized(this) {
            cachedChannels ?: runCatching {
                openAssetStream(context, ASSET_FILE_NAME)?.use { stream ->
                    parseGzipTsv(stream)
                } ?: emptyList()
            }.onFailure { err ->
                Log.w(TAG, "Unable to read bundled asset $ASSET_FILE_NAME", err)
            }.getOrDefault(emptyList()).also { loaded ->
                if (loaded.isNotEmpty()) {
                    cachedChannels = loaded
                    com.example.playback.DeveloperDiagnosticsState.updateCatalogCounts(bundledCount = loaded.size)
                }
            }
        }
        if (maxTotal >= full.size) full else prioritizeForCap(full, maxTotal)
    }

    suspend fun loadDirectoryExpansion(context: Context): List<Channel> = withContext(Dispatchers.IO) {
        cachedExpansionChannels ?: synchronized(this) {
            cachedExpansionChannels ?: runCatching {
                openAssetStream(context, EXPANSION_ASSET_FILE_NAME)?.use { stream ->
                    parseGzipTsv(stream, allowMetadataOnly = true)
                } ?: emptyList()
            }.onFailure { err ->
                Log.w(TAG, "Unable to read expansion asset $EXPANSION_ASSET_FILE_NAME", err)
            }.getOrDefault(emptyList()).also { loaded ->
                if (loaded.isNotEmpty()) {
                    cachedExpansionChannels = loaded
                }
            }
        }
    }

    suspend fun loadFullCombinedCatalog(context: Context): List<Channel> = withContext(Dispatchers.IO) {
        val starter = CatalogSeeder.starterAllDirectoryChannels
        val live = loadGlobalCatalog(context, Int.MAX_VALUE)
        val expansion = loadDirectoryExpansion(context)
        val mergedLive = mergePreferringExisting(starter, live)
        val mergedFull = mergePreferringExisting(mergedLive, expansion)
        val playableCount = mergedFull.count { it.isLivePlayable }
        com.example.playback.DeveloperDiagnosticsState.updateCatalogCounts(
            bundledCount = live.size,
            uniqueCount = mergedFull.size,
            playableCount = playableCount
        )
        mergedFull
    }

    /**
     * Computes exact dashboard stats directly from an in-memory channel list in ~20ms
     * so cold-start UI immediately shows 30,351 Total / 10,429 Playable / BD counts
     * without waiting for Room SQLite insertion.
     */
    fun computeStatsFromList(channels: List<Channel>): com.example.data.local.LocalCatalogStats {
        if (channels.isEmpty()) return com.example.data.local.LocalCatalogStats()
        var playable = 0L
        var verifiedWorking = 0L
        var ytLive = 0L
        var pending = 0L
        var metaOnly = 0L
        var broken = 0L
        var authReq = 0L
        var invalidUrl = 0L
        var disabled = 0L
        var missingLogos = 0L
        var httpsLogos = 0L
        var httpLogos = 0L
        var bdTotal = 0
        var bdLive = 0
        var inTotal = 0
        var inLive = 0
        val countries = HashSet<String>(256)
        val cats = HashMap<String, Int>(64)
        val countryTotals = HashMap<String, Long>(256)
        val countryLive = HashMap<String, Long>(256)
        val countryVerified = HashMap<String, Long>(256)
        val countryPending = HashMap<String, Long>(256)
        val countryMeta = HashMap<String, Long>(256)

        for (ch in channels) {
            val cc = ch.countryCode.trim().uppercase()
            if (cc.isNotEmpty()) {
                countries.add(cc)
                countryTotals[cc] = (countryTotals[cc] ?: 0L) + 1L
            }
            val catKey = ch.category.trim().lowercase()
            if (catKey.isNotEmpty()) cats[catKey] = (cats[catKey] ?: 0) + 1
            if (ch.logoUrl.isBlank()) missingLogos++
            else if (ch.logoUrl.startsWith("https://", ignoreCase = true)) httpsLogos++
            else if (ch.logoUrl.startsWith("http://", ignoreCase = true)) httpLogos++

            val isPlayable = ch.isLivePlayable
            val isMetaOnly = ch.streamUrl.isBlank() && ch.youtubeChannelId.isBlank() && ch.youtubeVideoId.isBlank()
            val isYt = ch.playbackMethod == PlaybackMethod.YOUTUBE_EMBED.value && isPlayable
            if (isPlayable) {
                playable++
                if (cc.isNotEmpty()) countryLive[cc] = (countryLive[cc] ?: 0L) + 1L
                if (ch.streamVerified || ch.healthStatus == "healthy") {
                    verifiedWorking++
                    if (cc.isNotEmpty()) countryVerified[cc] = (countryVerified[cc] ?: 0L) + 1L
                }
                if (isYt) ytLive++
            } else if (isMetaOnly) {
                metaOnly++
                if (cc.isNotEmpty()) countryMeta[cc] = (countryMeta[cc] ?: 0L) + 1L
            } else {
                when (ch.status) {
                    ChannelStatus.BROKEN.value -> broken++
                    ChannelStatus.AUTH_REQUIRED.value -> authReq++
                    ChannelStatus.INVALID_URL.value -> invalidUrl++
                    ChannelStatus.DISABLED.value -> disabled++
                    else -> {
                        pending++
                        if (cc.isNotEmpty()) countryPending[cc] = (countryPending[cc] ?: 0L) + 1L
                    }
                }
            }
            if (cc == "BD") {
                bdTotal++
                if (isPlayable) bdLive++
            } else if (cc == "IN") {
                inTotal++
                if (isPlayable) inLive++
            }
        }
        val countryAgg = countries.associateWith { cc ->
            com.example.data.local.CountryAggregateRow(
                countryCode = cc,
                totalCount = countryTotals[cc] ?: 0L,
                livePlayableCount = countryLive[cc] ?: 0L,
                verifiedWorkingCount = countryVerified[cc] ?: 0L,
                pendingVerificationCount = countryPending[cc] ?: 0L,
                metadataOnlyCount = countryMeta[cc] ?: 0L
            )
        }
        return com.example.data.local.LocalCatalogStats(
            totalChannels = channels.size.toLong(),
            availablePlayableChannels = playable,
            verifiedWorkingChannels = verifiedWorking,
            youtubeLiveChannels = ytLive,
            pendingVerificationChannels = pending,
            metadataOnlyChannels = metaOnly,
            brokenUnavailableChannels = broken,
            authRequiredChannels = authReq,
            disabledChannels = disabled,
            invalidUrlChannels = invalidUrl,
            missingLogoChannels = missingLogos,
            httpsLogoChannels = httpsLogos,
            httpLogoChannels = httpLogos,
            countriesWithChannelsCount = countries.size,
            categoriesWithChannelsCount = cats.size,
            bdTotalCount = bdTotal,
            bdLiveCount = bdLive,
            inTotalCount = inTotal,
            inLiveCount = inLive,
            countryStats = countryAgg,
            categoryCounts = cats,
            isSeeded = true
        )
    }

    /**
     * Builds a priority startup slice keeping ALL Bangladesh & India channels and top
     * live playable global channels immediately visible in memory before Room finishes seeding.
     */
    fun buildPriorityStartupSlice(full: List<Channel>, limit: Int = 2_500): List<Channel> {
        if (full.size <= limit) return full
        return full.sortedWith(
            compareBy<Channel> {
                when (it.countryCode.uppercase()) {
                    "BD" -> 0
                    "IN" -> 1
                    else -> 2
                }
            }
                .thenByDescending { it.isLivePlayable }
                .thenByDescending { it.streamVerified || it.healthStatus == "healthy" }
                .thenByDescending { it.featured }
                .thenByDescending { it.popular }
                .thenByDescending { it.viewCount }
                .thenBy { it.name.lowercase() }
        ).take(limit)
    }

    /**
     * Parses the gzipped TSV stream directly. Visible for unit testing.
     * Format per line:
     * id \t name \t countryCode \t category \t language \t streamUrl \t logoUrl \t officialWebsite \t streamFormat [\t status \t healthStatus]
     */
    fun parseGzipTsv(inputStream: InputStream): List<Channel> =
        parseGzipTsv(inputStream, allowMetadataOnly = false)

    fun parseGzipTsv(inputStream: InputStream, allowMetadataOnly: Boolean): List<Channel> {
        val result = ArrayList<Channel>(if (allowMetadataOnly) 20_500 else 10_500)
        GZIPInputStream(inputStream).use { gzip ->
            BufferedReader(InputStreamReader(gzip, Charsets.UTF_8), 32 * 1024).use { reader ->
                reader.lineSequence().forEach { line ->
                    if (line.isBlank()) return@forEach
                    val parts = line.split('\t')
                    if (parts.size < 6) return@forEach
                    val id = parts[0].trim()
                    val name = parts[1].trim()
                    val rawCountry = parts[2].trim().uppercase()
                    val countryCode = if (rawCountry == "UK") "GB" else rawCountry
                    val category = parts[3].trim().ifBlank { "National TV" }
                    val language = parts.getOrNull(4)?.trim().orEmpty()
                    val streamUrl = parts[5].trim()
                    if (id.isEmpty() || name.isEmpty() || countryCode.length < 2) return@forEach
                    if (id == "iptv_BTVChittagong_bd") return@forEach

                    val hasValidHttp = streamUrl.startsWith("http://") || streamUrl.startsWith("https://")
                    if (!hasValidHttp && !(allowMetadataOnly && streamUrl.isEmpty())) return@forEach

                    val logoUrl = parts.getOrNull(6)?.trim().orEmpty()
                    val officialWebsite = parts.getOrNull(7)?.trim().orEmpty()
                    val rawFormat = parts.getOrNull(8)?.trim().orEmpty()
                    val streamFormat = rawFormat.ifBlank {
                        val lowerUrl = streamUrl.lowercase().substringBefore('?').substringBefore('#')
                        when {
                            lowerUrl.contains(".mpd") -> "DASH"
                            lowerUrl.endsWith(".mp4") || lowerUrl.endsWith(".m4v") -> "MP4"
                            lowerUrl.endsWith(".flv") -> "FLV"
                            lowerUrl.endsWith(".ts") || lowerUrl.contains("/stream/channelid/") || lowerUrl.contains("/stream/service/") -> "MPEG-TS"
                            lowerUrl.contains(".m3u8") -> "HLS"
                            else -> "OTHER"
                        }
                    }
                    val rawStatus = parts.getOrNull(9)?.trim().orEmpty()
                    val rawHealth = parts.getOrNull(10)?.trim().orEmpty()

                    val statusValue = when {
                        rawStatus.isNotEmpty() -> rawStatus
                        hasValidHttp -> ChannelStatus.ACTIVE.value
                        else -> ChannelStatus.PENDING_STREAM.value
                    }
                    val healthValue = when {
                        rawHealth.isNotEmpty() -> rawHealth
                        hasValidHttp -> "unknown"
                        else -> "metadata_only"
                    }
                    val playbackMethod = if (streamFormat.equals("YOUTUBE", ignoreCase = true)) {
                        PlaybackMethod.YOUTUBE_EMBED.value
                    } else {
                        PlaybackMethod.DIRECT_HLS.value
                    }

                    val countryObj = WorldCountriesCatalog.findByCode(countryCode)
                    val countryName = countryObj?.name ?: countryCode
                    val countryFlag = countryObj?.flagEmoji ?: WorldCountriesCatalog.isoToFlagEmoji(countryCode)
                    val normName = name.lowercase()
                    val slug = normName.replace("+", " plus ").replace(Regex("[^a-z0-9]+"), "_").trim('_').take(50)
                    val urlKey = streamUrl.lowercase().substringAfter("://", "").substringBefore("?").take(64)
                    val dupKey = "${countryCode.lowercase()}__${slug}__${urlKey.replace(Regex("[^a-z0-9.]+"), "_").trim('_').take(40)}".take(128)
                    val desc = buildString {
                        append(countryName)
                        append(" • ")
                        append(category)
                        if (language.isNotBlank()) append(" • $language")
                    }.take(240)

                    result.add(
                        Channel(
                            id = id,
                            name = name,
                            logoUrl = logoUrl,
                            countryCode = countryCode,
                            countryName = countryName,
                            countryFlag = countryFlag,
                            category = category,
                            language = language,
                            networkType = "Public",
                            description = desc,
                            officialWebsite = officialWebsite,
                            streamUrl = streamUrl,
                            streamFormat = streamFormat,
                            playbackMethod = playbackMethod,
                            status = statusValue,
                            healthStatus = healthValue,
                            healthError = "",
                            source = if (allowMetadataOnly) "iptv_org_directory" else "iptv_org_bundled",
                            nameLower = normName.take(120),
                            duplicateKey = dupKey,
                            streamVerified = false,
                            featured = false,
                            popular = false,
                            trending = false,
                            accessType = "Free",
                            playbackType = if (hasValidHttp) "Live Stream" else "Metadata Only"
                        )
                    )
                }
            }
        }
        return result
    }

    /**
     * When a device memory cap applies (e.g., ultra-low RAM phones), always preserve
     * priority regions (BD, IN, PK, US, GB) and key hubs (Movie TV, Drama TV, Cartoon TV,
     * Kids TV, Sports TV) before filling remaining slots alphabetically.
     */
    fun prioritizeForCap(all: List<Channel>, maxTotal: Int): List<Channel> {
        if (all.size <= maxTotal || maxTotal <= 0) return all.take(maxTotal.coerceAtLeast(0))
        val priorityCountries = setOf("BD", "IN", "PK", "US", "GB")
        val priorityCategories = setOf("Movie TV", "Drama TV", "Cartoon TV", "Kids TV", "Sports TV")
        val priority = ArrayList<Channel>(minOf(all.size, maxTotal))
        val rest = ArrayList<Channel>()
        for (ch in all) {
            if (ch.countryCode.uppercase() in priorityCountries || ch.category in priorityCategories) {
                priority.add(ch)
            } else {
                rest.add(ch)
            }
        }
        if (priority.size >= maxTotal) return priority.take(maxTotal)
        val out = ArrayList<Channel>(maxTotal)
        out.addAll(priority)
        out.addAll(rest.take(maxTotal - priority.size))
        return out
    }

    /**
     * Merges curated baseline/remote channels with bundled asset channels without overwriting
     * any existing curated, verified, or Firestore channel or duplicating stream URLs.
     */
    fun mergePreferringExisting(existing: List<Channel>, bundled: List<Channel>): List<Channel> {
        if (bundled.isEmpty()) return existing
        val byId = LinkedHashMap<String, Channel>(existing.size + bundled.size)
        val idByUrl = HashMap<String, String>(existing.size + bundled.size)
        val idByNormKey = HashMap<String, String>(existing.size + bundled.size)

        existing.forEach { ch ->
            if (ch.id == "iptv_BTVChittagong_bd") return@forEach
            byId[ch.id] = ch
            val u = ch.streamUrl.trim().lowercase()
            if (u.isNotEmpty()) idByUrl.putIfAbsent(u, ch.id)
            val nk = CatalogSeeder.normalizedIdentityKey(ch)
            if (nk.isNotEmpty()) idByNormKey.putIfAbsent(nk, ch.id)
        }
        bundled.forEach { ch ->
            val existingById = byId[ch.id]
            if (existingById != null) {
                byId[ch.id] = com.example.data.network.BulkCatalogParser.backfillMissingMetadata(existingById, ch)
                return@forEach
            }
            val u = ch.streamUrl.trim().lowercase()
            val matchIdByUrl = if (u.isNotEmpty()) idByUrl[u] else null
            if (matchIdByUrl != null) {
                byId[matchIdByUrl]?.let { prev ->
                    byId[matchIdByUrl] = com.example.data.network.BulkCatalogParser.backfillMissingMetadata(prev, ch)
                }
                return@forEach
            }
            val nk = CatalogSeeder.normalizedIdentityKey(ch)
            val matchIdByNorm = if (nk.isNotEmpty()) idByNormKey[nk] else null
            if (matchIdByNorm != null) {
                byId[matchIdByNorm]?.let { prev ->
                    byId[matchIdByNorm] = com.example.data.network.BulkCatalogParser.backfillMissingMetadata(prev, ch)
                }
                return@forEach
            }
            byId[ch.id] = ch
            if (u.isNotEmpty()) idByUrl[u] = ch.id
            if (nk.isNotEmpty()) idByNormKey[nk] = ch.id
        }
        return byId.values.toList()
    }
}
