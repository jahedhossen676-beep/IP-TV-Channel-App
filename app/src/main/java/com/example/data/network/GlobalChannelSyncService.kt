package com.example.data.network

import android.util.JsonReader
import android.util.JsonToken
import com.example.data.model.Channel
import com.example.data.model.ChannelStatus
import com.example.data.model.PlaybackMethod
import com.example.data.seed.CatalogSeeder
import com.example.data.seed.WorldCountriesCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.CookieJar
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.io.InputStreamReader
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class SyncProgress(
    val stage: String,
    val discoveredCount: Int = 0
)

data class MetadataDiscoveryResult(
    val channels: List<Channel> = emptyList(),
    val totalScanned: Int = 0,
    val duplicateSkipped: Int = 0,
    val invalidOrClosedSkipped: Int = 0,
    val metadataOnlyCount: Int = 0,
    val pendingStreamCount: Int = 0,
    val countriesCovered: Int = 0,
    val bangladeshCount: Int = 0,
    val indiaCount: Int = 0,
    val otherCountriesCount: Int = 0
)

data class StreamHealthCheckResult(
    val channelId: String,
    val channelName: String,
    val isHealthy: Boolean,
    val errorMessage: String = "",
    val statusCategory: String = if (isHealthy) "healthy" else "broken",
    val httpCode: Int? = null,
    val responseTimeMs: Long = 0L,
    val isHttps: Boolean = false,
    val hasCorsHeader: Boolean = false,
    val detectedFormat: String = "",
    val isPermanent: Boolean = false
)

internal fun OkHttpClient.Builder.applySafeNetworkPolicy(
    requireHttps: Boolean
): OkHttpClient.Builder = cookieJar(CookieJar.NO_COOKIES)
    .followSslRedirects(!requireHttps)
    .addInterceptor(Interceptor { chain ->
        val initial = chain.request()
        if (!BulkCatalogParser.isSafeHttpUrl(initial.url.toString())) {
            throw IOException("Blocked unsafe or local target URL")
        }
        if (requireHttps && !initial.isHttps) {
            throw IOException("Blocked cleartext HTTP on HTTPS-only endpoint")
        }
        val response = chain.proceed(initial)
        if (initial.isHttps && !response.request.isHttps) {
            response.close()
            throw IOException("Blocked unsafe HTTPS-to-HTTP downgrade redirect")
        }
        response
    })
    .addNetworkInterceptor(Interceptor { chain ->
        val req = chain.request()
        if (!BulkCatalogParser.isSafeHttpUrl(req.url.toString())) {
            throw IOException("Blocked redirect to unsafe or local address")
        }
        val cleanReq = if (!req.isHttps && (req.header("Authorization") != null || req.header("Cookie") != null)) {
            req.newBuilder().removeHeader("Authorization").removeHeader("Cookie").build()
        } else {
            req
        }
        chain.proceed(cleanReq)
    })

class GlobalChannelSyncService(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .applySafeNetworkPolicy(requireHttps = true)
        .build(),
    private val healthClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .applySafeNetworkPolicy(requireHttps = false)
        .build()
) {
    enum class YouTubeWatchLiveStatus {
        ACTIVE_LIVE,
        VOD_OR_ENDED,
        EMBED_DISABLED,
        UNREACHABLE
    }

    companion object {
        private const val API_BASE = "https://iptv-org.github.io/api"
        private const val URL_LANGUAGES = "$API_BASE/languages.json"
        private const val URL_FEEDS = "$API_BASE/feeds.json"
        private const val URL_STREAMS = "$API_BASE/streams.json"
        private const val URL_LOGOS = "$API_BASE/logos.json"
        private const val URL_CHANNELS = "$API_BASE/channels.json"

        private val YT_VIDEO_ID_REGEX = Regex(
            """(?:youtube\.com/(?:watch\?v=|embed/|live/)|youtu\.be/)([a-zA-Z0-9_-]{11})""",
            RegexOption.IGNORE_CASE
        )
        private val YT_CHANNEL_ID_REGEX = Regex(
            """youtube\.com/channel/(UC[a-zA-Z0-9_-]{20,26})""",
            RegexOption.IGNORE_CASE
        )
        private val YT_EMBED_LIVE_VIDEO_REGEX = Regex(
            """"videoId"\s*:\s*"([a-zA-Z0-9_-]{11})"""",
            RegexOption.IGNORE_CASE
        )

        const val DEFAULT_429_COOLDOWN_MS = 5 * 60_000L
        const val MIN_HOST_INTERVAL_MS = 220L

        val PRIORITY_COUNTRIES: Set<String> = setOf(
            "BD", "IN", "PK", "NP", "LK", "AF", "US", "GB", "CA", "AU",
            "DE", "FR", "IT", "ES", "PT", "NL", "TR", "SA", "AE", "QA",
            "CN", "JP", "KR", "ID", "MY", "TH", "SG", "BR", "AR", "MX",
            "ZA", "EG", "NG", "KE"
        )

        fun extractYouTubeVideoId(url: String): String =
            YT_VIDEO_ID_REGEX.find(url)?.groupValues?.getOrNull(1).orEmpty()

        fun extractYouTubeChannelId(url: String): String =
            YT_CHANNEL_ID_REGEX.find(url)?.groupValues?.getOrNull(1).orEmpty()

        fun isYouTubeUrl(url: String): Boolean {
            val lower = url.lowercase()
            return lower.contains("youtube.com/") || lower.contains("youtu.be/")
        }

        /**
         * Strictly differentiates active YouTube livestreams from VOD uploads, ended broadcasts,
         * and embed-restricted videos so VOD channels are never marked as Live Working.
         */
        fun classifyYouTubeWatchHtml(html: String): YouTubeWatchLiveStatus {
            if (html.isBlank()) return YouTubeWatchLiveStatus.UNREACHABLE
            val hasEmbedDisabled = html.contains("EMBEDDING_DISABLED", ignoreCase = true) ||
                html.contains("\"playableInEmbed\":false", ignoreCase = true)
            if (hasEmbedDisabled) {
                return YouTubeWatchLiveStatus.EMBED_DISABLED
            }
            val isOfflineStatus = html.contains("\"status\":\"LIVE_STREAM_OFFLINE\"", ignoreCase = true) ||
                html.contains("\"status\":\"ERROR\"", ignoreCase = true)
            if (isOfflineStatus) {
                return YouTubeWatchLiveStatus.VOD_OR_ENDED
            }
            val isLiveNow = html.contains("\"isLiveNow\":true", ignoreCase = true) ||
                html.contains("\"isLive\":true", ignoreCase = true) ||
                (html.contains("\"isLiveContent\":true", ignoreCase = true) &&
                    html.contains("liveBroadcastDetails", ignoreCase = true) &&
                    !html.contains("\"endTimestamp\"", ignoreCase = true) &&
                    !html.contains("\"isLive\":false", ignoreCase = true))
            if (isLiveNow) {
                return YouTubeWatchLiveStatus.ACTIVE_LIVE
            }
            val looksLikeVodOrEnded = html.contains("\"isLive\":false", ignoreCase = true) ||
                html.contains("\"endTimestamp\"", ignoreCase = true) ||
                html.contains("\"videoDetails\"", ignoreCase = true) ||
                html.contains("\"playabilityStatus\"", ignoreCase = true)
            return if (looksLikeVodOrEnded) {
                YouTubeWatchLiveStatus.VOD_OR_ENDED
            } else {
                YouTubeWatchLiveStatus.UNREACHABLE
            }
        }

        fun hasActiveYouTubeChannelLive(html: String): Boolean {
            if (html.isBlank()) return false
            return html.contains("\"isLive\":true", ignoreCase = true) ||
                html.contains("\"isLiveNow\":true", ignoreCase = true) ||
                (html.contains("liveBroadcastDetails", ignoreCase = true) &&
                    !html.contains("\"endTimestamp\"", ignoreCase = true) &&
                    YT_EMBED_LIVE_VIDEO_REGEX.containsMatchIn(html))
        }

        /**
         * Normalizes non-ISO country codes returned by iptv-org (e.g. "UK" -> "GB")
         * so channels match our ISO 3166-1 alpha-2 Country database.
         */
        fun normalizeCountryCode(raw: String): String {
            val upper = raw.trim().uppercase()
            return if (upper == "UK") "GB" else upper
        }

        internal data class ProbePayloadVerdict(
            val isHealthy: Boolean,
            val errorMessage: String = "",
            val statusCategory: String = "healthy",
            val detectedFormat: String = "",
            val isPermanent: Boolean = false,
            val isHlsManifest: Boolean = false
        )

        /**
         * Classifies an HTTP 2xx stream probe payload honestly:
         * - Rejects HTML (incl. UTF-8 BOM), JSON error pages, empty bodies, and FLV streams
         * - Detects HLS (#EXTM3U), DASH (<MPD), MPEG-TS (0x47 sync byte), MP4 (ftyp), WebM/MKV
         * - Rejects non-media garbage when URL/metadata claims a manifest (HLS/DASH)
         */
        internal fun classifyProbePayload(
            bytes: ByteArray,
            contentType: String,
            lowerUrl: String,
            declaredFormat: String,
            isManifest: Boolean
        ): ProbePayloadVerdict {
            val bytesRead = bytes.size
            val lowerCt = contentType.lowercase()
            val preview = if (bytesRead > 0) String(bytes, 0, bytesRead, Charsets.UTF_8) else ""
            val trimmedPreview = preview.removePrefix("\uFEFF").trimStart()
            val looksLikeHtmlError = lowerCt.contains("text/html") ||
                trimmedPreview.startsWith("<!DOCTYPE html", ignoreCase = true) ||
                trimmedPreview.startsWith("<html", ignoreCase = true)
            if (looksLikeHtmlError) {
                return ProbePayloadVerdict(
                    isHealthy = false,
                    errorMessage = "Invalid URL: returned web page instead of live stream",
                    statusCategory = "invalid_url",
                    isPermanent = true
                )
            }
            if (bytesRead <= 0) {
                return ProbePayloadVerdict(
                    isHealthy = false,
                    errorMessage = "Empty response body (0 bytes)",
                    statusCategory = "broken"
                )
            }
            val isMpegTs = bytes[0] == 0x47.toByte()
            val isFlv = (bytesRead >= 3 &&
                bytes[0] == 'F'.code.toByte() &&
                bytes[1] == 'L'.code.toByte() &&
                bytes[2] == 'V'.code.toByte()) ||
                lowerCt.contains("video/x-flv") ||
                lowerUrl.substringBefore('?').substringBefore('#').endsWith(".flv")
            val isMp4Box = bytesRead >= 12 &&
                bytes[4] == 'f'.code.toByte() &&
                bytes[5] == 't'.code.toByte() &&
                bytes[6] == 'y'.code.toByte() &&
                bytes[7] == 'p'.code.toByte()
            val isHlsManifest = preview.contains("#EXTM3U", ignoreCase = true)
            val isDashManifest = preview.contains("<MPD", ignoreCase = true)
            val isWebmOrMkv = lowerCt.contains("webm") || lowerCt.contains("matroska")
            val isJsonError = lowerCt.contains("application/json") ||
                (trimmedPreview.startsWith("{") && !isMpegTs)

            if (isFlv && !isHlsManifest && !isDashManifest) {
                return ProbePayloadVerdict(
                    isHealthy = false,
                    errorMessage = "Unsupported format: Flash Video (FLV) is not natively supported by Android ExoPlayer",
                    statusCategory = "unsupported_format",
                    detectedFormat = "FLV",
                    isPermanent = true
                )
            }
            if (isJsonError && !isHlsManifest && !isDashManifest) {
                return ProbePayloadVerdict(
                    isHealthy = false,
                    errorMessage = "Invalid URL: returned JSON response instead of live stream",
                    statusCategory = "invalid_url",
                    isPermanent = true
                )
            }
            val detectedFmt = when {
                isHlsManifest -> "HLS"
                isDashManifest -> "DASH"
                isMpegTs -> "MPEG-TS"
                isMp4Box || lowerCt.contains("mp4") -> "MP4"
                lowerCt.contains("webm") -> "WEBM"
                lowerCt.contains("matroska") -> "MKV"
                else -> declaredFormat.ifBlank { "OTHER" }
            }
            if (isManifest &&
                !isMpegTs &&
                !isDashManifest &&
                !isHlsManifest &&
                !isMp4Box &&
                !isWebmOrMkv
            ) {
                return ProbePayloadVerdict(
                    isHealthy = false,
                    errorMessage = "Invalid manifest header (expected HLS #EXTM3U or DASH MPD)",
                    statusCategory = "invalid_url",
                    detectedFormat = detectedFmt,
                    isPermanent = true
                )
            }
            return ProbePayloadVerdict(
                isHealthy = true,
                detectedFormat = detectedFmt,
                isHlsManifest = isHlsManifest
            )
        }

        private val fallbackLanguageNames = mapOf(
            "ben" to "Bengali",
            "eng" to "English",
            "hin" to "Hindi",
            "urd" to "Urdu",
            "ara" to "Arabic",
            "tam" to "Tamil",
            "tel" to "Telugu",
            "mal" to "Malayalam",
            "kan" to "Kannada",
            "mar" to "Marathi",
            "pan" to "Punjabi",
            "guj" to "Gujarati",
            "ori" to "Odia",
            "asm" to "Assamese",
            "nep" to "Nepali",
            "sin" to "Sinhala",
            "zho" to "Chinese",
            "cmn" to "Chinese",
            "yue" to "Cantonese",
            "jpn" to "Japanese",
            "kor" to "Korean",
            "fra" to "French",
            "spa" to "Spanish",
            "por" to "Portuguese",
            "deu" to "German",
            "ita" to "Italian",
            "rus" to "Russian",
            "tur" to "Turkish",
            "ind" to "Indonesian",
            "msa" to "Malay",
            "tha" to "Thai",
            "vie" to "Vietnamese",
            "fas" to "Persian",
            "pus" to "Pashto",
            "kur" to "Kurdish",
            "nld" to "Dutch",
            "pol" to "Polish",
            "ukr" to "Ukrainian",
            "swe" to "Swedish",
            "nor" to "Norwegian",
            "dan" to "Danish",
            "fin" to "Finnish",
            "ell" to "Greek",
            "heb" to "Hebrew",
            "swa" to "Swahili",
            "amh" to "Amharic",
            "hau" to "Hausa",
            "yor" to "Yoruba",
            "fil" to "Filipino",
            "mya" to "Burmese",
            "khm" to "Khmer"
        )
    }

    private val hostCooldownUntilMs = ConcurrentHashMap<String, Long>()
    private val hostLastRequestMs = ConcurrentHashMap<String, Long>()

    fun isHostInCooldown(host: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val clean = host.trim().lowercase()
        if (clean.isEmpty()) return false
        val until = hostCooldownUntilMs[clean] ?: return false
        if (nowMs >= until) {
            hostCooldownUntilMs.remove(clean)
            return false
        }
        return true
    }

    fun cooldownRemainingSeconds(host: String, nowMs: Long = System.currentTimeMillis()): Long {
        val until = hostCooldownUntilMs[host.trim().lowercase()] ?: return 0L
        return ((until - nowMs) / 1000L).coerceAtLeast(0L)
    }

    fun activeCooldownHosts(nowMs: Long = System.currentTimeMillis()): Map<String, Long> {
        val active = linkedMapOf<String, Long>()
        hostCooldownUntilMs.entries.forEach { (host, until) ->
            if (until > nowMs) active[host] = until else hostCooldownUntilMs.remove(host)
        }
        return active
    }

    fun clearHostCooldown(host: String) {
        hostCooldownUntilMs.remove(host.trim().lowercase())
    }

    fun clearAllCooldowns() {
        hostCooldownUntilMs.clear()
    }

    fun recordHost429(host: String, retryAfterHeader: String? = null, nowMs: Long = System.currentTimeMillis()) {
        val clean = host.trim().lowercase()
        if (clean.isEmpty()) return
        val retryAfterSec = retryAfterHeader?.trim()?.toLongOrNull()?.coerceIn(30L, 1800L)
        val cooldownMs = retryAfterSec?.times(1000L) ?: DEFAULT_429_COOLDOWN_MS
        hostCooldownUntilMs[clean] = nowMs + cooldownMs
    }

    private fun extractHost(url: String): String =
        runCatching { URI(url).host?.lowercase().orEmpty() }.getOrDefault("")

    private fun paceHostRequest(host: String) {
        val clean = host.trim().lowercase()
        if (clean.isEmpty()) return
        val now = System.currentTimeMillis()
        val last = hostLastRequestMs.put(clean, now) ?: 0L
        val elapsed = now - last
        if (elapsed in 0 until MIN_HOST_INTERVAL_MS) {
            runCatching { Thread.sleep(MIN_HOST_INTERVAL_MS - elapsed) }
        }
    }

    /**
     * Fetches real, publicly authorized channels from the open iptv-org API directory.
     * - Maps non-ISO codes (e.g. iptv-org's "UK") to ISO ("GB").
     * - Captures official broadcaster website URLs.
     * - When [priorityCountries] is supplied, scans the full directory without stopping early at
     *   alphabetical index 180 so South Asia (BD, IN, PK, NP, LK) and key nations are never skipped.
     */
    suspend fun fetchFromPublicDirectory(
        countryCodeFilter: String? = null,
        includePendingDirectory: Boolean = true,
        includeAllUnverified: Boolean = false,
        maxPerCountry: Int = 50,
        maxTotalChannels: Int = 35000,
        priorityCountries: Set<String> = emptySet(),
        maxPerPriorityCountry: Int = 350,
        onProgress: (SyncProgress) -> Unit = {}
    ): Result<List<Channel>> = withContext(Dispatchers.IO) {
        runCatching {
            onProgress(SyncProgress("Loading language directory..."))
            val languageMap = runCatching { fetchLanguageMap() }.getOrDefault(emptyMap()) + fallbackLanguageNames

            onProgress(SyncProgress("Loading broadcast language feeds..."))
            val feedLangMap = runCatching { fetchFeedLanguageMap() }.getOrDefault(emptyMap())

            onProgress(SyncProgress("Loading verified public streams..."))
            val streamCandidatesMap = fetchStreamCandidatesMap()

            onProgress(SyncProgress("Loading official channel logos..."))
            val logoMap = runCatching { fetchLogoMap() }.getOrDefault(emptyMap())

            onProgress(SyncProgress("Scanning global channel catalog..."))
            val priorityLiveCollected = mutableListOf<Channel>()
            val otherLiveCollected = mutableListOf<Channel>()
            val pendingCollected = mutableListOf<Channel>()
            val perCountryLiveCounts = mutableMapOf<String, Int>()
            val perCountryPendingCounts = mutableMapOf<String, Int>()
            val seenIds = mutableSetOf<String>()
            val targetCountry = countryCodeFilter?.let { normalizeCountryCode(it) }?.takeIf { it.length >= 2 }
            val normalizedPriorities = priorityCountries.map { normalizeCountryCode(it) }.toSet()

            val request = Request.Builder().url(URL_CHANNELS).build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("Directory API returned HTTP ${response.code}")
                }
                val body = response.body ?: error("Empty directory response")
                JsonReader(InputStreamReader(body.byteStream(), Charsets.UTF_8)).use { reader ->
                    reader.beginArray()
                    while (reader.hasNext()) {
                        var id = ""
                        var name = ""
                        var country = ""
                        var isNsfw = false
                        var closed = false
                        var network = ""
                        var website = ""
                        val categories = mutableListOf<String>()
                        val languages = mutableListOf<String>()

                        reader.beginObject()
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "id" -> id = reader.nextStringOrEmpty()
                                "name" -> name = reader.nextStringOrEmpty()
                                "country" -> country = normalizeCountryCode(reader.nextStringOrEmpty())
                                "is_nsfw" -> isNsfw = reader.nextBooleanOrFalse()
                                "closed" -> {
                                    if (reader.peek() == JsonToken.NULL) {
                                        reader.nextNull()
                                    } else {
                                        closed = reader.nextStringOrEmpty().isNotBlank()
                                    }
                                }
                                "network" -> network = reader.nextStringOrEmpty()
                                "website" -> website = reader.nextStringOrEmpty()
                                "categories" -> reader.readStringArray(categories)
                                "languages" -> reader.readStringArray(languages)
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()

                        if (id.isBlank() || name.isBlank() || country.length < 2 || isNsfw || closed) {
                            continue
                        }
                        if (targetCountry != null && !country.equals(targetCountry, ignoreCase = true)) {
                            continue
                        }

                        val streamCandidates = streamCandidatesMap[id].orEmpty()
                        val streamInfo = streamCandidates.firstOrNull()
                        val isLive = streamInfo != null
                        val isPriority = country in normalizedPriorities

                        if (!isLive && !includePendingDirectory && !includeAllUnverified) {
                            continue
                        }
                        if (targetCountry == null && !isLive && !includeAllUnverified && !(isPriority && includePendingDirectory && country == "BD")) {
                            // Prioritize verified live streams globally (plus BD pending directory if enabled)
                            continue
                        }

                        // Use SEPARATE live vs pending quotas so pending BD/IN entries never crowd out live streams!
                        val liveLimit = when {
                            targetCountry != null || includeAllUnverified -> maxTotalChannels
                            isPriority -> maxPerPriorityCountry
                            else -> maxPerCountry
                        }
                        val pendingLimit = when {
                            targetCountry != null -> maxTotalChannels
                            includeAllUnverified -> maxPerCountry
                            country == "BD" && includePendingDirectory -> 250
                            else -> 0
                        }
                        val currentLiveCount = perCountryLiveCounts[country] ?: 0
                        val currentPendingCount = perCountryPendingCounts[country] ?: 0
                        if (isLive && currentLiveCount >= liveLimit) {
                            continue
                        }
                        if (!isLive && currentPendingCount >= pendingLimit) {
                            continue
                        }

                        val safeId = "iptv_" + id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(110)
                        if (safeId == "iptv_BTVChittagong_bd") {
                            continue
                        }
                        if (!seenIds.add(safeId)) {
                            continue
                        }

                        val countryObj = WorldCountriesCatalog.findByCode(country)
                        val countryName = countryObj?.name ?: country
                        val countryFlag = countryObj?.flagEmoji ?: WorldCountriesCatalog.isoToFlagEmoji(country)

                        val primaryCategory = categories
                            .map { CatalogSeeder.normalizeCategoryName(it) }
                            .firstOrNull()
                            ?: if (network.contains("gov", ignoreCase = true)) "Government TV" else "National TV"

                        val mergedLangCodes = (languages + feedLangMap[id].orEmpty()).distinct()
                        val primaryLang = mergedLangCodes
                            .mapNotNull { code -> languageMap[code.lowercase()] ?: code.uppercase().takeIf { it.length == 3 } }
                            .firstOrNull()
                            ?.let { if (it == "Panjabi") "Punjabi" else it }
                            ?: inferPrimaryLanguageForCountry(country)

                        val cleanWebsite = website.trim().takeIf {
                            BulkCatalogParser.isSafeHttpUrl(it)
                        }?.take(280).orEmpty()

                        val rawStreamUrl = streamInfo?.url.orEmpty().trim()
                        val safeStreamUrl = if (isLive && BulkCatalogParser.isSafeHttpUrl(rawStreamUrl)) {
                            rawStreamUrl.take(1000)
                        } else {
                            ""
                        }
                        val effectiveLive = safeStreamUrl.isNotEmpty()
                        val format = detectFormat(safeStreamUrl)
                        val playbackMethod = if (format == "YOUTUBE") {
                            PlaybackMethod.YOUTUBE_EMBED.value
                        } else {
                            PlaybackMethod.DIRECT_HLS.value
                        }
                        val status = if (effectiveLive) {
                            ChannelStatus.ACTIVE.value
                        } else {
                            ChannelStatus.PENDING_STREAM.value
                        }
                        val cleanName = name.take(120)
                        val networkLabel = network.ifBlank { "Public" }.take(40)
                        val metadataDesc = buildString {
                            append(countryName)
                            append(" • $primaryCategory")
                            append(" • ${primaryLang.take(60)}")
                            if (networkLabel.isNotBlank()) append(" ($networkLabel)")
                        }.take(240)
                        val safeLogo = logoMap[id].orEmpty().takeIf { BulkCatalogParser.isSafeHttpUrl(it) }?.take(1000).orEmpty()

                        val channelObj = Channel(
                            id = safeId,
                            name = cleanName,
                            logoUrl = safeLogo,
                            countryCode = country.take(10),
                            countryName = countryName.take(80),
                            countryFlag = countryFlag,
                            category = primaryCategory,
                            language = primaryLang.take(60),
                            networkType = networkLabel,
                            description = metadataDesc,
                            officialWebsite = cleanWebsite,
                            streamUrl = safeStreamUrl,
                            streamFormat = format,
                            playbackMethod = playbackMethod,
                            status = status,
                            healthStatus = if (effectiveLive) "unknown" else "metadata_only",
                            source = "iptv_org",
                            nameLower = cleanName.lowercase(),
                            duplicateKey = BulkCatalogParser.computeDuplicateKey(country, cleanName, safeStreamUrl),
                            streamVerified = false,
                            playbackType = if (effectiveLive) "Pending Verification" else "Metadata Only",
                            featured = false,
                            popular = effectiveLive && currentLiveCount == 0,
                            trending = false,
                            viewCount = 0L
                        )

                        when {
                            isLive && (isPriority || targetCountry != null) -> {
                                priorityLiveCollected += channelObj
                                perCountryLiveCounts[country] = currentLiveCount + 1
                            }
                            isLive -> {
                                otherLiveCollected += channelObj
                                perCountryLiveCounts[country] = currentLiveCount + 1
                            }
                            else -> {
                                pendingCollected += channelObj
                                perCountryPendingCounts[country] = currentPendingCount + 1
                            }
                        }

                        val totalFound = priorityLiveCollected.size + otherLiveCollected.size + pendingCollected.size
                        if (totalFound % 40 == 0) {
                            onProgress(SyncProgress("Discovered $totalFound channels...", totalFound))
                        }
                        if (targetCountry != null && priorityLiveCollected.size >= maxTotalChannels) {
                            break
                        }
                    }
                }
            }
            val liveCombined = (priorityLiveCollected + otherLiveCollected).take(maxTotalChannels)
            val remainingForPending = (maxTotalChannels - liveCombined.size).coerceAtLeast(0)
            if (targetCountry != null || includeAllUnverified) {
                liveCombined + pendingCollected.take(remainingForPending)
            } else {
                // Keep all discovered live channels first, then include BD pending directory entries if enabled
                liveCombined + if (includePendingDirectory) pendingCollected else emptyList()
            }
        }
    }

    /**
     * Full Metadata Sync across the complete live iptv-org public directory (30,000+ active channels).
     * Never invents names, logos, or stream URLs, and never marks unverified URLs as Working:
     * - No stream URL -> status="pending_stream", healthStatus="metadata_only", playbackType="Metadata Only"
     * - Stream URL discovered -> status="pending_stream", healthStatus="unknown", streamVerified=false,
     *   playbackType="Pending Verification" (until real playback/first-frame verification runs!)
     * - Priority order: Bangladesh (BD), India (IN), then all other countries worldwide.
     */
    suspend fun discoverFullMetadataCatalog(
        onProgress: (SyncProgress) -> Unit = {}
    ): Result<MetadataDiscoveryResult> = withContext(Dispatchers.IO) {
        runCatching {
            onProgress(SyncProgress("Loading language directory..."))
            val languageMap = runCatching { fetchLanguageMap() }.getOrDefault(emptyMap()) + fallbackLanguageNames

            onProgress(SyncProgress("Loading broadcast language feeds..."))
            val feedLangMap = runCatching { fetchFeedLanguageMap() }.getOrDefault(emptyMap())

            onProgress(SyncProgress("Loading public stream feeds..."))
            val streamCandidatesMap = runCatching { fetchStreamCandidatesMap() }.getOrDefault(emptyMap())

            onProgress(SyncProgress("Loading official channel logos..."))
            val logoMap = runCatching { fetchLogoMap() }.getOrDefault(emptyMap())

            onProgress(SyncProgress("Scanning complete iptv-org catalog..."))
            val priorityChannels = ArrayList<Channel>(2000)
            val otherChannels = ArrayList<Channel>(30000)
            val seenIds = HashSet<String>(35000)
            val countriesSeen = HashSet<String>(256)
            var totalScanned = 0
            var invalidOrClosedSkipped = 0
            var duplicateSkipped = 0
            var metadataOnlyCount = 0
            var pendingStreamCount = 0
            var bdCount = 0
            var inCount = 0

            val request = Request.Builder().url(URL_CHANNELS).build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("Directory API returned HTTP ${response.code}")
                }
                val body = response.body ?: error("Empty directory response")
                JsonReader(InputStreamReader(body.byteStream(), Charsets.UTF_8)).use { reader ->
                    reader.beginArray()
                    while (reader.hasNext()) {
                        totalScanned++
                        var id = ""
                        var name = ""
                        var country = ""
                        var isNsfw = false
                        var closed = false
                        var network = ""
                        var website = ""
                        val categories = mutableListOf<String>()
                        val languages = mutableListOf<String>()

                        reader.beginObject()
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "id" -> id = reader.nextStringOrEmpty()
                                "name" -> name = reader.nextStringOrEmpty()
                                "country" -> country = normalizeCountryCode(reader.nextStringOrEmpty())
                                "is_nsfw" -> isNsfw = reader.nextBooleanOrFalse()
                                "closed" -> {
                                    if (reader.peek() == JsonToken.NULL) {
                                        reader.nextNull()
                                    } else {
                                        closed = reader.nextStringOrEmpty().isNotBlank()
                                    }
                                }
                                "network" -> network = reader.nextStringOrEmpty()
                                "website" -> website = reader.nextStringOrEmpty()
                                "categories" -> reader.readStringArray(categories)
                                "languages" -> reader.readStringArray(languages)
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()

                        if (id.isBlank() || name.isBlank() || country.length < 2 || isNsfw || closed) {
                            invalidOrClosedSkipped++
                            continue
                        }

                        val safeId = "iptv_" + id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(110)
                        if (safeId == "iptv_BTVChittagong_bd") {
                            duplicateSkipped++
                            continue
                        }
                        if (!seenIds.add(safeId)) {
                            duplicateSkipped++
                            continue
                        }

                        val streamCandidates = streamCandidatesMap[id].orEmpty()
                        val rawStreamUrl = streamCandidates.firstOrNull()?.url.orEmpty().trim()
                        val safeStreamUrl = if (rawStreamUrl.length <= 1000 && BulkCatalogParser.isSafeHttpUrl(rawStreamUrl)) {
                            rawStreamUrl
                        } else {
                            ""
                        }
                        val hasStream = safeStreamUrl.isNotEmpty()
                        val format = if (hasStream) detectFormat(safeStreamUrl) else "HLS"
                        val playbackMethod = when {
                            format == "YOUTUBE" -> PlaybackMethod.YOUTUBE_EMBED.value
                            hasStream -> PlaybackMethod.DIRECT_HLS.value
                            else -> PlaybackMethod.OFFICIAL_PORTAL.value
                        }

                        val countryObj = WorldCountriesCatalog.findByCode(country)
                        val countryName = countryObj?.name ?: country
                        val countryFlag = countryObj?.flagEmoji ?: WorldCountriesCatalog.isoToFlagEmoji(country)
                        val primaryCategory = categories
                            .map { CatalogSeeder.normalizeCategoryName(it) }
                            .firstOrNull()
                            ?: if (network.contains("gov", ignoreCase = true)) "Government TV" else "National TV"

                        val mergedLangCodes = (languages + feedLangMap[id].orEmpty()).distinct()
                        val primaryLang = mergedLangCodes
                            .mapNotNull { code -> languageMap[code.lowercase()] ?: code.uppercase().takeIf { it.length == 3 } }
                            .firstOrNull()
                            ?.let { if (it == "Panjabi") "Punjabi" else it }
                            ?: inferPrimaryLanguageForCountry(country)

                        val cleanWebsite = website.trim().takeIf { BulkCatalogParser.isSafeHttpUrl(it) }?.take(280).orEmpty()
                        val safeLogo = logoMap[id].orEmpty().takeIf { BulkCatalogParser.isSafeHttpUrl(it) }?.take(1000).orEmpty()
                        val cleanName = name.take(120)
                        val networkLabel = network.ifBlank { "Public" }.take(40)
                        val feedNote = if (streamCandidates.size > 1) " • ${streamCandidates.size} feeds found" else ""
                        val metadataDesc = "$countryName • $primaryCategory • ${primaryLang.take(60)} ($networkLabel)$feedNote".take(240)

                        val channelObj = Channel(
                            id = safeId,
                            name = cleanName,
                            logoUrl = safeLogo,
                            countryCode = country.take(10),
                            countryName = countryName.take(80),
                            countryFlag = countryFlag,
                            category = primaryCategory,
                            language = primaryLang.take(60),
                            networkType = networkLabel,
                            description = metadataDesc,
                            officialWebsite = cleanWebsite,
                            streamUrl = safeStreamUrl,
                            streamFormat = format,
                            playbackMethod = playbackMethod,
                            status = ChannelStatus.PENDING_STREAM.value,
                            healthStatus = if (hasStream) "unknown" else "metadata_only",
                            source = "iptv_org",
                            nameLower = cleanName.lowercase(),
                            duplicateKey = BulkCatalogParser.computeDuplicateKey(country, cleanName, safeStreamUrl),
                            streamVerified = false,
                            accessType = "Free",
                            playbackType = if (hasStream) "Pending Verification" else "Metadata Only",
                            featured = false,
                            popular = false,
                            trending = false,
                            viewCount = 0L
                        )

                        countriesSeen.add(country)
                        when (country) {
                            "BD" -> {
                                bdCount++
                                priorityChannels.add(channelObj)
                            }
                            "IN" -> {
                                inCount++
                                priorityChannels.add(channelObj)
                            }
                            else -> otherChannels.add(channelObj)
                        }
                        if (hasStream) pendingStreamCount++ else metadataOnlyCount++

                        val totalFound = priorityChannels.size + otherChannels.size
                        if (totalFound % 500 == 0) {
                            onProgress(SyncProgress("Discovered $totalFound channels across ${countriesSeen.size} countries...", totalFound))
                        }
                    }
                }
            }

            val combined = ArrayList<Channel>(priorityChannels.size + otherChannels.size)
            combined.addAll(priorityChannels)
            combined.addAll(otherChannels)
            MetadataDiscoveryResult(
                channels = combined,
                totalScanned = totalScanned,
                duplicateSkipped = duplicateSkipped,
                invalidOrClosedSkipped = invalidOrClosedSkipped,
                metadataOnlyCount = metadataOnlyCount,
                pendingStreamCount = pendingStreamCount,
                countriesCovered = countriesSeen.size,
                bangladeshCount = bdCount,
                indiaCount = inCount,
                otherCountriesCount = combined.size - bdCount - inCount
            )
        }
    }

    /**
     * Parses a public M3U/M3U8 playlist either from an HTTP(S) URL or raw #EXTM3U text.
     */
    suspend fun parseM3uSource(urlOrRawText: String): Result<List<Channel>> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = urlOrRawText.trim()
            require(trimmed.isNotEmpty()) { "M3U URL or playlist content is required." }

            val isRemoteUrl = trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            val rawText = if (isRemoteUrl) {
                require(BulkCatalogParser.isSafeHttpUrl(trimmed)) {
                    "Blocked unsafe or private M3U playlist URL."
                }
                val request = Request.Builder().url(trimmed).build()
                healthClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) error("Playlist download failed: HTTP ${response.code}")
                    response.body?.string() ?: error("Empty playlist body")
                }
            } else {
                trimmed
            }

            val lines = rawText.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
            val channels = mutableListOf<Channel>()
            var pendingExtInf: String? = null
            var pendingExtGrp = ""
            var pendingReferrer = ""
            var pendingUserAgent = ""

            for (line in lines) {
                if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                    pendingExtInf = line
                    pendingExtGrp = ""
                    pendingReferrer = ""
                    pendingUserAgent = ""
                } else if (line.startsWith("#EXTGRP:", ignoreCase = true)) {
                    pendingExtGrp = line.substringAfter(':', "").trim()
                } else if (line.startsWith("#EXTVLCOPT:", ignoreCase = true)) {
                    val opt = line.substringAfter(':', "").trim()
                    when {
                        opt.startsWith("http-referrer=", ignoreCase = true) -> {
                            val v = opt.substringAfter('=').trim()
                            if (BulkCatalogParser.isSafeHttpUrl(v)) pendingReferrer = v
                        }
                        opt.startsWith("http-user-agent=", ignoreCase = true) -> {
                            val v = opt.substringAfter('=').trim().take(280)
                            if (v.isNotEmpty()) pendingUserAgent = v
                        }
                    }
                } else if (!line.startsWith("#") && (line.startsWith("http://", ignoreCase = true) || line.startsWith("https://", ignoreCase = true))) {
                    val info = pendingExtInf.orEmpty()
                    val grpFallback = pendingExtGrp
                    val refHeader = pendingReferrer
                    val uaHeader = pendingUserAgent
                    pendingExtInf = null
                    pendingExtGrp = ""
                    pendingReferrer = ""
                    pendingUserAgent = ""

                    val commaIdx = info.lastIndexOf(',')
                    val title = if (commaIdx >= 0 && commaIdx + 1 < info.length) {
                        info.substring(commaIdx + 1).trim()
                    } else {
                        "Live Channel ${channels.size + 1}"
                    }

                    val logo = extractExtInfAttr(info, "tvg-logo")
                    val countryRaw = normalizeCountryCode(extractExtInfAttr(info, "tvg-country"))
                    val langRaw = extractExtInfAttr(info, "tvg-language")
                    val groupRaw = extractExtInfAttr(info, "group-title").ifBlank { grpFallback }

                    val countryObj = WorldCountriesCatalog.findByCode(countryRaw)
                    val code = countryObj?.code ?: countryRaw.takeIf { it.length == 2 } ?: "INT"
                    val countryName = countryObj?.name ?: "International"
                    val flag = countryObj?.flagEmoji ?: "🌐"

                    val category = CatalogSeeder.normalizeCategoryName(groupRaw.ifBlank { "International TV" })
                    val language = langRaw.ifBlank { "English" }.take(60)
                    val safeId = "m3u_${(code + "_" + title).lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(80)}_${channels.size}"

                    val cleanTitle = title.take(120)
                    val safeLogo = logo.takeIf { BulkCatalogParser.isSafeHttpUrl(it) }?.take(1000).orEmpty()
                    if (!BulkCatalogParser.isSafeHttpUrl(line)) continue
                    val safeStream = line.take(1000)
                    if (refHeader.isNotBlank() || uaHeader.isNotBlank()) {
                        IptvOrgLiveApi.registerInlineHeaders(safeStream, refHeader, uaHeader)
                    }
                    channels += Channel(
                        id = safeId,
                        name = cleanTitle,
                        logoUrl = safeLogo,
                        countryCode = code,
                        countryName = countryName,
                        countryFlag = flag,
                        category = category,
                        language = language,
                        networkType = "Public",
                        description = "$countryName • $category • $language".take(240),
                        streamUrl = safeStream,
                        streamFormat = detectFormat(safeStream),
                        status = ChannelStatus.ACTIVE.value,
                        healthStatus = "unknown",
                        source = "m3u",
                        nameLower = cleanTitle.lowercase(),
                        duplicateKey = BulkCatalogParser.computeDuplicateKey(code, cleanTitle, safeStream),
                        streamVerified = false
                    )
                    if (channels.size >= 5000) break
                }
            }
            require(channels.isNotEmpty()) { "No valid http/https streams found in playlist." }
            channels
        }
    }

    /**
     * Probes a single channel stream URL immediately (used by Admin re-test & URL editor).
     */
    suspend fun checkSingleStream(
        channel: Channel,
        respectCooldown: Boolean = false
    ): StreamHealthCheckResult = withContext(Dispatchers.IO) {
        probeSingleStream(channel, respectCooldown = respectCooldown)
    }

    /**
     * Probes an arbitrary candidate stream URL (e.g. discovered from an official website or secondary directory)
     * with optional Referer and User-Agent headers.
     */
    suspend fun probeCandidateStream(
        channelId: String,
        channelName: String,
        streamUrl: String,
        format: String = "HLS",
        referer: String = "",
        customUserAgent: String = "",
        youtubeChannelId: String = "",
        youtubeVideoId: String = "",
        respectCooldown: Boolean = true
    ): StreamHealthCheckResult = withContext(Dispatchers.IO) {
        val detectedFmt = format.ifBlank { detectFormat(streamUrl) }
        val method = if (detectedFmt.equals("YOUTUBE", ignoreCase = true) || isYouTubeUrl(streamUrl)) {
            PlaybackMethod.YOUTUBE_EMBED.value
        } else {
            PlaybackMethod.DIRECT_HLS.value
        }
        val candidate = Channel(
            id = channelId,
            name = channelName,
            streamUrl = streamUrl.trim(),
            streamFormat = detectedFmt,
            playbackMethod = method,
            youtubeChannelId = youtubeChannelId,
            youtubeVideoId = youtubeVideoId
        )
        probeSingleStream(
            candidate,
            referer = referer,
            customUserAgent = customUserAgent,
            respectCooldown = respectCooldown
        )
    }

    /**
     * Fetches candidate stream URLs from the open iptv-org country M3U playlist
     * (complements streams.json and official broadcaster website discovery).
     */
    suspend fun fetchCountryPlaylistStreams(countryCode: String): Map<String, List<String>> = withContext(Dispatchers.IO) {
        val cleanCode = normalizeCountryCode(countryCode).lowercase()
        if (cleanCode.length != 2) return@withContext emptyMap()
        runCatching {
            val playlistUrl = "https://iptv-org.github.io/iptv/countries/$cleanCode.m3u"
            val request = Request.Builder().url(playlistUrl).build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyMap()
                val text = response.body?.string().orEmpty()
                val map = linkedMapOf<String, MutableList<String>>()
                var pendingName = ""
                text.lineSequence().forEach { rawLine ->
                    val line = rawLine.trim()
                    if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                        pendingName = line.substringAfterLast(',', "").trim()
                            .replace(Regex("\\s*\\([^)]*\\)\\s*$"), "")
                            .trim()
                    } else if (!line.startsWith("#") && BulkCatalogParser.isSafeHttpUrl(line)) {
                        if (pendingName.isNotBlank()) {
                            val normKey = normalizeChannelMatchKey(pendingName)
                            map.getOrPut(normKey) { mutableListOf() }.add(line)
                        }
                        pendingName = ""
                    }
                }
                map.mapValues { it.value.distinct() }
            }
        }.getOrDefault(emptyMap())
    }

    private fun normalizeChannelMatchKey(name: String): String =
        name.lowercase().replace(Regex("[^a-z0-9]"), "")

    private data class CachedHealthProbe(
        val result: StreamHealthCheckResult,
        val cachedAtMs: Long,
        val ttlMs: Long
    ) {
        fun isValid(nowMs: Long): Boolean = (nowMs - cachedAtMs) < ttlMs
    }

    private val streamHealthCache = ConcurrentHashMap<String, CachedHealthProbe>()

    fun clearHealthProbeCache() {
        streamHealthCache.clear()
    }

    fun healthProbeCacheSize(): Int = streamHealthCache.size

    private fun cacheHealthResult(urlKey: String, result: StreamHealthCheckResult) {
        if (urlKey.isBlank()) return
        val ttlMs = when {
            result.isPermanent -> 30 * 60_000L // 30 min cache for 404/410/invalid
            result.isHealthy -> 15 * 60_000L   // 15 min cache for verified healthy
            else -> 5 * 60_000L                // 5 min cache for transient/timeout/5xx
        }
        if (streamHealthCache.size > 2_000) {
            val now = System.currentTimeMillis()
            streamHealthCache.entries.removeIf { !it.value.isValid(now) }
            if (streamHealthCache.size > 2_000) streamHealthCache.clear()
        }
        streamHealthCache[urlKey] = CachedHealthProbe(
            result = result,
            cachedAtMs = System.currentTimeMillis(),
            ttlMs = ttlMs
        )
    }

    /**
     * Probes live stream URLs concurrently (capped at 6 global, max 2 per host)
     * to avoid hammering concentrated CDNs while detecting offline, invalid, or auth-gated streams.
     */
    suspend fun checkStreamsHealth(
        channels: List<Channel>,
        skipCooldownHosts: Boolean = true,
        useCache: Boolean = true
    ): List<StreamHealthCheckResult> = coroutineScope {
        val globalSemaphore = Semaphore(6)
        val perHostSemaphores = ConcurrentHashMap<String, Semaphore>()
        channels.filter {
            it.streamUrl.isNotBlank() ||
                (it.isYouTubeEmbed && (it.hasYouTubeLiveVideo || it.hasOfficialYouTubeChannel))
        }
            .map { ch ->
                async(Dispatchers.IO) {
                    val hostKey = extractHost(ch.streamUrl.trim()).ifEmpty { "_default" }
                    val hostSemaphore = perHostSemaphores.computeIfAbsent(hostKey) { Semaphore(2) }
                    globalSemaphore.withPermit {
                        hostSemaphore.withPermit {
                            probeSingleStream(ch, respectCooldown = skipCooldownHosts, useCache = useCache)
                        }
                    }
                }
            }
            .awaitAll()
    }

    private fun probeSingleStream(
        channel: Channel,
        referer: String = "",
        customUserAgent: String = "",
        respectCooldown: Boolean = true,
        useCache: Boolean = true
    ): StreamHealthCheckResult {
        val rawUrl = channel.streamUrl.trim().ifBlank {
            if (channel.isYouTubeEmbed) channel.bestYouTubeWatchUrl() else ""
        }
        val cacheKey = rawUrl.lowercase()
        if (useCache && cacheKey.isNotBlank()) {
            val cached = streamHealthCache[cacheKey]
            if (cached != null && cached.isValid(System.currentTimeMillis())) {
                return cached.result.copy(
                    channelId = channel.id,
                    channelName = channel.name
                )
            }
        }
        val isHttps = rawUrl.startsWith("https://", ignoreCase = true)
        if (!BulkCatalogParser.isSafeHttpUrl(rawUrl)) {
            return StreamHealthCheckResult(
                channelId = channel.id,
                channelName = channel.name,
                isHealthy = false,
                errorMessage = if (rawUrl.isEmpty()) {
                    "Empty stream URL (no active broadcast link)"
                } else {
                    "Invalid, blocked, or non-HTTP(S) stream URL"
                },
                statusCategory = "invalid_url",
                isHttps = isHttps,
                isPermanent = true
            )
        }

        val host = extractHost(rawUrl)
        if (respectCooldown && isHostInCooldown(host)) {
            val remSec = cooldownRemainingSeconds(host)
            return StreamHealthCheckResult(
                channelId = channel.id,
                channelName = channel.name,
                isHealthy = false,
                errorMessage = "HTTP 429 Cooldown active for $host (${remSec}s remaining)",
                statusCategory = "temporarily_unavailable",
                httpCode = 429,
                isHttps = isHttps,
                detectedFormat = if (channel.isYouTubeEmbed || isYouTubeUrl(rawUrl)) "YOUTUBE" else channel.streamFormat,
                isPermanent = false
            )
        }

        val resolvedHeaders = com.example.playback.OfficialBroadcasterIntegration.headersForStreamUri(rawUrl)
        val effectiveReferer = referer.ifBlank {
            resolvedHeaders.entries.firstOrNull { it.key.equals("Referer", ignoreCase = true) }?.value.orEmpty()
        }
        val effectiveUserAgent = customUserAgent.ifBlank {
            resolvedHeaders.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
                ?: "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
        }

        if (channel.isYouTubeEmbed || isYouTubeUrl(rawUrl)) {
            return probeYouTubeStream(channel, rawUrl, isHttps, effectiveUserAgent).also {
                if (useCache) cacheHealthResult(cacheKey, it)
            }
        }

        var lastResult: StreamHealthCheckResult? = null
        // Retry once on transient HTTP 5xx or timeout; never retry permanent 4xx or 429
        for (attempt in 0..1) {
            val result = probeSingleStreamOnce(channel, rawUrl, isHttps, effectiveUserAgent, effectiveReferer, host)
            val isTransient = !result.isHealthy && !result.isPermanent && (
                result.httpCode in setOf(500, 502, 503, 504) ||
                    result.statusCategory in setOf("timeout", "temporarily_unavailable") ||
                    (result.httpCode == null && result.statusCategory == "broken")
                )
            lastResult = result
            if (!isTransient || attempt == 1) {
                if (useCache) cacheHealthResult(cacheKey, result)
                return result
            }
            runCatching { Thread.sleep(350L) }
        }
        return (lastResult ?: StreamHealthCheckResult(
            channelId = channel.id,
            channelName = channel.name,
            isHealthy = false,
            errorMessage = "Probe did not complete",
            statusCategory = "temporarily_unavailable",
            isHttps = isHttps
        )).also {
            if (useCache) cacheHealthResult(cacheKey, it)
        }
    }

    private fun probeYouTubeStream(
        channel: Channel,
        rawUrl: String,
        isHttps: Boolean,
        userAgent: String
    ): StreamHealthCheckResult {
        val startedNs = System.nanoTime()
        val videoId = extractYouTubeVideoId(rawUrl).ifBlank { channel.youtubeVideoId.trim() }
        val ytChannelId = extractYouTubeChannelId(rawUrl).ifBlank { channel.youtubeChannelId.trim() }

        return try {
            paceHostRequest("www.youtube.com")
            if (videoId.isNotBlank()) {
                val watchUrl = "https://www.youtube.com/watch?v=$videoId"
                val oembedUrl = "https://www.youtube.com/oembed?url=${
                    URLEncoder.encode(watchUrl, "UTF-8")
                }&format=json"
                val req = Request.Builder()
                    .url(oembedUrl)
                    .header("User-Agent", userAgent)
                    .header("Accept", "application/json")
                    .build()
                healthClient.newCall(req).execute().use { resp ->
                    val elapsedMs = ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(0L)
                    val code = resp.code
                    if (code == 429) {
                        recordHost429("www.youtube.com", resp.header("Retry-After"))
                        return StreamHealthCheckResult(
                            channelId = channel.id,
                            channelName = channel.name,
                            isHealthy = false,
                            errorMessage = "HTTP 429 YouTube rate limit (cooldown activated)",
                            statusCategory = "temporarily_unavailable",
                            httpCode = 429,
                            responseTimeMs = elapsedMs,
                            isHttps = isHttps,
                            detectedFormat = "YOUTUBE",
                            isPermanent = false
                        )
                    }
                    if (!resp.isSuccessful) {
                        val isPerm404 = code == 404 || code == 410 || code == 400
                        val cat = when {
                            isPerm404 -> "http_404"
                            code == 403 -> "http_403"
                            code == 401 -> "auth_required"
                            else -> "broken"
                        }
                        val msg = when {
                            isPerm404 -> "YouTube Live video unavailable or ended (HTTP $code)"
                            code == 401 || code == 403 -> "YouTube embedding restricted by owner (HTTP $code)"
                            else -> "YouTube oEmbed returned HTTP $code"
                        }
                        return StreamHealthCheckResult(
                            channelId = channel.id,
                            channelName = channel.name,
                            isHealthy = false,
                            errorMessage = msg,
                            statusCategory = cat,
                            httpCode = code,
                            responseTimeMs = elapsedMs,
                            isHttps = isHttps,
                            detectedFormat = "YOUTUBE",
                            isPermanent = isPerm404
                        )
                    }
                    val body = resp.body?.string().orEmpty()
                    val title = runCatching { JSONObject(body).optString("title", "") }.getOrDefault("")
                    if (title.isBlank()) {
                        return StreamHealthCheckResult(
                            channelId = channel.id,
                            channelName = channel.name,
                            isHealthy = false,
                            errorMessage = "Empty YouTube oEmbed metadata",
                            statusCategory = "broken",
                            httpCode = code,
                            responseTimeMs = elapsedMs,
                            isHttps = isHttps,
                            detectedFormat = "YOUTUBE"
                        )
                    }
                }
                // oEmbed returns HTTP 200 for VOD uploads too; verify watch page for an active live broadcast
                paceHostRequest("www.youtube.com")
                val watchReq = Request.Builder()
                    .url(watchUrl)
                    .header("User-Agent", userAgent)
                    .header("Accept", "text/html")
                    .build()
                healthClient.newCall(watchReq).execute().use { watchResp ->
                    val elapsedMs = ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(0L)
                    val watchCode = watchResp.code
                    if (watchCode == 429) {
                        recordHost429("www.youtube.com", watchResp.header("Retry-After"))
                        return StreamHealthCheckResult(
                            channelId = channel.id,
                            channelName = channel.name,
                            isHealthy = false,
                            errorMessage = "HTTP 429 YouTube rate limit (cooldown activated)",
                            statusCategory = "temporarily_unavailable",
                            httpCode = 429,
                            responseTimeMs = elapsedMs,
                            isHttps = isHttps,
                            detectedFormat = "YOUTUBE",
                            isPermanent = false
                        )
                    }
                    if (!watchResp.isSuccessful) {
                        val isPerm404 = watchCode == 404 || watchCode == 410
                        return StreamHealthCheckResult(
                            channelId = channel.id,
                            channelName = channel.name,
                            isHealthy = false,
                            errorMessage = "YouTube watch page returned HTTP $watchCode",
                            statusCategory = if (isPerm404) "http_404" else "broken",
                            httpCode = watchCode,
                            responseTimeMs = elapsedMs,
                            isHttps = isHttps,
                            detectedFormat = "YOUTUBE",
                            isPermanent = isPerm404
                        )
                    }
                    val html = watchResp.body?.charStream()?.use { reader ->
                        readUpToChars(reader, 262_144)
                    }.orEmpty()
                    return when (classifyYouTubeWatchHtml(html)) {
                        YouTubeWatchLiveStatus.ACTIVE_LIVE -> StreamHealthCheckResult(
                            channelId = channel.id,
                            channelName = channel.name,
                            isHealthy = true,
                            errorMessage = "",
                            statusCategory = "healthy",
                            httpCode = watchCode,
                            responseTimeMs = elapsedMs,
                            isHttps = isHttps,
                            hasCorsHeader = false,
                            detectedFormat = "YOUTUBE",
                            isPermanent = false
                        )
                        YouTubeWatchLiveStatus.EMBED_DISABLED -> StreamHealthCheckResult(
                            channelId = channel.id,
                            channelName = channel.name,
                            isHealthy = false,
                            errorMessage = "YouTube embedding restricted by broadcaster (Error 101/150)",
                            statusCategory = "http_403",
                            httpCode = watchCode,
                            responseTimeMs = elapsedMs,
                            isHttps = isHttps,
                            detectedFormat = "YOUTUBE",
                            isPermanent = false
                        )
                        YouTubeWatchLiveStatus.VOD_OR_ENDED -> StreamHealthCheckResult(
                            channelId = channel.id,
                            channelName = channel.name,
                            isHealthy = false,
                            errorMessage = "YouTube video is VOD-only or livestream ended (not currently live)",
                            statusCategory = "broken",
                            httpCode = watchCode,
                            responseTimeMs = elapsedMs,
                            isHttps = isHttps,
                            detectedFormat = "YOUTUBE",
                            isPermanent = false
                        )
                        YouTubeWatchLiveStatus.UNREACHABLE -> StreamHealthCheckResult(
                            channelId = channel.id,
                            channelName = channel.name,
                            isHealthy = false,
                            errorMessage = "Unable to verify active YouTube live broadcast",
                            statusCategory = "broken",
                            httpCode = watchCode,
                            responseTimeMs = elapsedMs,
                            isHttps = isHttps,
                            detectedFormat = "YOUTUBE",
                            isPermanent = false
                        )
                    }
                }
            } else if (ytChannelId.isNotBlank()) {
                val livePageUrl = "https://www.youtube.com/channel/$ytChannelId/live"
                val req = Request.Builder()
                    .url(livePageUrl)
                    .header("User-Agent", userAgent)
                    .header("Accept", "text/html")
                    .build()
                healthClient.newCall(req).execute().use { resp ->
                    val elapsedMs = ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(0L)
                    val code = resp.code
                    if (code == 429) {
                        recordHost429("www.youtube.com", resp.header("Retry-After"))
                        return StreamHealthCheckResult(
                            channelId = channel.id,
                            channelName = channel.name,
                            isHealthy = false,
                            errorMessage = "HTTP 429 YouTube rate limit (cooldown activated)",
                            statusCategory = "broken",
                            httpCode = 429,
                            responseTimeMs = elapsedMs,
                            isHttps = isHttps,
                            detectedFormat = "YOUTUBE"
                        )
                    }
                    if (!resp.isSuccessful) {
                        val isPerm = code == 404 || code == 410
                        return StreamHealthCheckResult(
                            channelId = channel.id,
                            channelName = channel.name,
                            isHealthy = false,
                            errorMessage = "Official YouTube channel returned HTTP $code",
                            statusCategory = if (isPerm) "http_404" else "broken",
                            httpCode = code,
                            responseTimeMs = elapsedMs,
                            isHttps = isHttps,
                            detectedFormat = "YOUTUBE",
                            isPermanent = isPerm
                        )
                    }
                    val html = resp.body?.charStream()?.use { reader ->
                        readUpToChars(reader, 262_144)
                    }.orEmpty()
                    val hasLiveStream = hasActiveYouTubeChannelLive(html)
                    return if (hasLiveStream) {
                        StreamHealthCheckResult(
                            channelId = channel.id,
                            channelName = channel.name,
                            isHealthy = true,
                            errorMessage = "",
                            statusCategory = "healthy",
                            httpCode = code,
                            responseTimeMs = elapsedMs,
                            isHttps = isHttps,
                            detectedFormat = "YOUTUBE"
                        )
                    } else {
                        StreamHealthCheckResult(
                            channelId = channel.id,
                            channelName = channel.name,
                            isHealthy = false,
                            errorMessage = "Official YouTube channel has no active livestream right now",
                            statusCategory = "broken",
                            httpCode = code,
                            responseTimeMs = elapsedMs,
                            isHttps = isHttps,
                            detectedFormat = "YOUTUBE",
                            isPermanent = false
                        )
                    }
                }
            } else {
                StreamHealthCheckResult(
                    channelId = channel.id,
                    channelName = channel.name,
                    isHealthy = false,
                    errorMessage = "Missing YouTube Video ID or Channel ID",
                    statusCategory = "invalid_url",
                    isHttps = isHttps,
                    detectedFormat = "YOUTUBE",
                    isPermanent = true
                )
            }
        } catch (e: Exception) {
            val elapsedMs = ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(0L)
            StreamHealthCheckResult(
                channelId = channel.id,
                channelName = channel.name,
                isHealthy = false,
                errorMessage = (e.localizedMessage ?: e.javaClass.simpleName).take(120),
                statusCategory = "broken",
                responseTimeMs = elapsedMs,
                isHttps = isHttps,
                detectedFormat = "YOUTUBE"
            )
        }
    }

    private fun probeSingleStreamOnce(
        channel: Channel,
        rawUrl: String,
        isHttps: Boolean,
        userAgent: String,
        referer: String = "",
        host: String = extractHost(rawUrl)
    ): StreamHealthCheckResult {
        val startedNs = System.nanoTime()
        return try {
            paceHostRequest(host)
            val lowerUrl = rawUrl.lowercase()
            val isManifest = lowerUrl.contains(".m3u8") || lowerUrl.contains(".mpd") ||
                channel.streamFormat.equals("HLS", ignoreCase = true) ||
                channel.streamFormat.equals("DASH", ignoreCase = true)
            val requestBuilder = Request.Builder()
                .url(rawUrl)
                .header("Accept", "application/vnd.apple.mpegurl, application/dash+xml, video/mp2t, */*")
                .header("User-Agent", userAgent)
            if (referer.isNotBlank() && BulkCatalogParser.isSafeHttpUrl(referer)) {
                requestBuilder.header("Referer", referer)
            }
            if (!isManifest) {
                requestBuilder.header("Range", "bytes=0-2048")
            }
            val request = requestBuilder.build()

            healthClient.newCall(request).execute().use { response ->
                val elapsedMs = ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(0L)
                val code = response.code
                val hasCors = !response.header("Access-Control-Allow-Origin").isNullOrBlank()
                if (!response.isSuccessful) {
                    if (code == 429) {
                        recordHost429(host, response.header("Retry-After"))
                    }
                    val isPerm = code == 404 || code == 410
                    val statusCategory = when {
                        code == 404 || code == 410 -> "http_404"
                        code == 451 -> "region_restricted"
                        code == 403 -> "http_403"
                        code == 401 -> "auth_required"
                        code == 429 || code in 500..599 -> "temporarily_unavailable"
                        else -> "broken"
                    }
                    val errText = when (code) {
                        404, 410 -> "HTTP $code Not Found (stream path expired or removed)"
                        451 -> "HTTP 451 Unavailable For Legal Reasons (geo/region restricted)"
                        403 -> "HTTP 403 Forbidden (broadcaster access/token/geo restricted)"
                        401 -> "HTTP 401 Unauthorized (authorization or session token required)"
                        429 -> "HTTP 429 Too Many Requests (host cooldown active)"
                        in 500..599 -> "HTTP $code Server temporarily unavailable"
                        else -> "HTTP $code"
                    }
                    return StreamHealthCheckResult(
                        channelId = channel.id,
                        channelName = channel.name,
                        isHealthy = false,
                        errorMessage = errText,
                        statusCategory = statusCategory,
                        httpCode = code,
                        responseTimeMs = elapsedMs,
                        isHttps = isHttps,
                        hasCorsHeader = hasCors,
                        isPermanent = isPerm
                    )
                }
                val contentType = response.header("Content-Type")?.lowercase().orEmpty()
                val buf = runCatching {
                    response.body?.byteStream()?.use { readUpToBytes(it, 4096) } ?: ByteArray(0)
                }.getOrDefault(ByteArray(0))
                val bytesRead = buf.size
                val preview = if (bytesRead > 0) String(buf, 0, bytesRead, Charsets.UTF_8) else ""
                val verdict = classifyProbePayload(
                    bytes = buf,
                    contentType = contentType,
                    lowerUrl = lowerUrl,
                    declaredFormat = channel.streamFormat,
                    isManifest = isManifest
                )
                if (!verdict.isHealthy) {
                    return StreamHealthCheckResult(
                        channelId = channel.id,
                        channelName = channel.name,
                        isHealthy = false,
                        errorMessage = if (verdict.statusCategory == "broken" && bytesRead <= 0) {
                            "Empty response body (HTTP $code, 0 bytes)"
                        } else {
                            verdict.errorMessage
                        },
                        statusCategory = verdict.statusCategory,
                        httpCode = code,
                        responseTimeMs = elapsedMs,
                        isHttps = isHttps,
                        hasCorsHeader = hasCors,
                        detectedFormat = verdict.detectedFormat,
                        isPermanent = verdict.isPermanent
                    )
                }
                val detectedFmt = verdict.detectedFormat
                val isHlsManifest = verdict.isHlsManifest

                // For HLS master playlists, resolve & verify the first variant media playlist
                if (isHlsManifest && preview.contains("#EXT-X-STREAM-INF", ignoreCase = true)) {
                    val lines = preview.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
                    val variantRef = lines.indices.firstNotNullOfOrNull { idx ->
                        if (lines[idx].startsWith("#EXT-X-STREAM-INF", ignoreCase = true) &&
                            idx + 1 < lines.size &&
                            !lines[idx + 1].startsWith("#")
                        ) lines[idx + 1] else null
                    }
                    if (!variantRef.isNullOrBlank()) {
                        val finalBaseUrl = response.request.url.toString()
                        val resolvedVariant = runCatching {
                            java.net.URI(finalBaseUrl).resolve(variantRef).toString()
                        }.getOrNull()
                        if (!resolvedVariant.isNullOrBlank() && BulkCatalogParser.isSafeHttpUrl(resolvedVariant)) {
                            val subReqBuilder = Request.Builder()
                                .url(resolvedVariant)
                                .header("Accept", "application/vnd.apple.mpegurl, video/mp2t, */*")
                                .header("User-Agent", userAgent)
                            if (referer.isNotBlank() && BulkCatalogParser.isSafeHttpUrl(referer)) {
                                subReqBuilder.header("Referer", referer)
                            }
                            healthClient.newCall(subReqBuilder.build()).execute().use { subResp ->
                                val subCode = subResp.code
                                if (!subResp.isSuccessful) {
                                    if (subCode == 429) {
                                        recordHost429(extractHost(resolvedVariant), subResp.header("Retry-After"))
                                    }
                                    val subCategory = when {
                                        subCode == 404 || subCode == 410 -> "http_404"
                                        subCode == 451 -> "region_restricted"
                                        subCode == 403 -> "http_403"
                                        subCode == 401 -> "auth_required"
                                        subCode == 429 || subCode in 500..599 -> "temporarily_unavailable"
                                        else -> "broken"
                                    }
                                    return StreamHealthCheckResult(
                                        channelId = channel.id,
                                        channelName = channel.name,
                                        isHealthy = false,
                                        errorMessage = if (subCode == 451) {
                                            "HLS variant HTTP 451 (geo/region restricted)"
                                        } else {
                                            "HLS variant returned HTTP $subCode"
                                        },
                                        statusCategory = subCategory,
                                        httpCode = subCode,
                                        responseTimeMs = elapsedMs,
                                        isHttps = isHttps,
                                        hasCorsHeader = hasCors,
                                        detectedFormat = detectedFmt,
                                        isPermanent = (subCode == 404 || subCode == 410)
                                    )
                                }
                                val subBuf = runCatching {
                                    subResp.body?.byteStream()?.use { readUpToBytes(it, 2048) } ?: ByteArray(0)
                                }.getOrDefault(ByteArray(0))
                                val subRead = subBuf.size
                                val subTxt = if (subRead > 0) String(subBuf, 0, subRead, Charsets.UTF_8) else ""
                                val subValid = subRead > 0 && (subBuf[0] == 0x47.toByte() || subTxt.contains("#EXTM3U", ignoreCase = true))
                                if (!subValid) {
                                    return StreamHealthCheckResult(
                                        channelId = channel.id,
                                        channelName = channel.name,
                                        isHealthy = false,
                                        errorMessage = "HLS variant playlist empty or invalid",
                                        statusCategory = "broken",
                                        httpCode = subCode,
                                        responseTimeMs = elapsedMs,
                                        isHttps = isHttps,
                                        hasCorsHeader = hasCors,
                                        detectedFormat = detectedFmt
                                    )
                                }
                            }
                        }
                    }
                }

                StreamHealthCheckResult(
                    channelId = channel.id,
                    channelName = channel.name,
                    isHealthy = true,
                    errorMessage = "",
                    statusCategory = "healthy",
                    httpCode = code,
                    responseTimeMs = elapsedMs,
                    isHttps = isHttps,
                    hasCorsHeader = hasCors,
                    detectedFormat = detectedFmt
                )
            }
        } catch (e: Exception) {
            val elapsedMs = ((System.nanoTime() - startedNs) / 1_000_000L).coerceAtLeast(0L)
            val isMalformed = e is IllegalArgumentException
            val isTimeout = e is java.net.SocketTimeoutException || e is java.io.InterruptedIOException
            val isDns = e is java.net.UnknownHostException
            val isConnect = e is java.net.ConnectException
            val cat = when {
                isMalformed -> "invalid_url"
                isTimeout -> "timeout"
                isDns || isConnect -> "temporarily_unavailable"
                else -> "broken"
            }
            val detailMsg = when {
                isDns -> "DNS lookup failed: ${(e.localizedMessage ?: "unknown host")}"
                isTimeout -> "Connection timeout: ${(e.localizedMessage ?: e.javaClass.simpleName)}"
                isConnect -> "Server connection refused/unreachable: ${(e.localizedMessage ?: e.javaClass.simpleName)}"
                else -> (e.localizedMessage ?: e.javaClass.simpleName)
            }.take(140)
            StreamHealthCheckResult(
                channelId = channel.id,
                channelName = channel.name,
                isHealthy = false,
                errorMessage = detailMsg,
                statusCategory = cat,
                responseTimeMs = elapsedMs,
                isHttps = isHttps,
                isPermanent = false
            )
        }
    }

    private data class StreamCandidate(val url: String, val priority: Int)
    private data class LogoCandidate(val url: String, val priority: Int)
    private data class FeedLangCandidate(val codes: List<String>, val isMain: Boolean)

    private fun fetchLanguageMap(): Map<String, String> {
        val map = mutableMapOf<String, String>()
        val request = Request.Builder().url(URL_LANGUAGES).build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return map
            val body = response.body ?: return map
            JsonReader(InputStreamReader(body.byteStream(), Charsets.UTF_8)).use { reader ->
                reader.beginArray()
                while (reader.hasNext()) {
                    var code = ""
                    var name = ""
                    reader.beginObject()
                    while (reader.hasNext()) {
                        when (reader.nextName()) {
                            "code" -> code = reader.nextStringOrEmpty().lowercase()
                            "name" -> name = reader.nextStringOrEmpty()
                            else -> reader.skipValue()
                        }
                    }
                    reader.endObject()
                    if (code.isNotBlank() && name.isNotBlank()) {
                        map[code] = name
                    }
                }
            }
        }
        return map
    }

    private fun fetchFeedLanguageMap(): Map<String, List<String>> {
        val best = mutableMapOf<String, FeedLangCandidate>()
        val request = Request.Builder().url(URL_FEEDS).build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyMap()
            val body = response.body ?: return emptyMap()
            JsonReader(InputStreamReader(body.byteStream(), Charsets.UTF_8)).use { reader ->
                reader.beginArray()
                while (reader.hasNext()) {
                    var channelId = ""
                    var isMain = false
                    val langs = mutableListOf<String>()
                    reader.beginObject()
                    while (reader.hasNext()) {
                        when (reader.nextName()) {
                            "channel" -> channelId = reader.nextStringOrEmpty()
                            "is_main" -> isMain = reader.nextBooleanOrFalse()
                            "languages" -> reader.readStringArray(langs)
                            else -> reader.skipValue()
                        }
                    }
                    reader.endObject()
                    if (channelId.isNotBlank() && langs.isNotEmpty()) {
                        val existing = best[channelId]
                        if (existing == null || (isMain && !existing.isMain)) {
                            best[channelId] = FeedLangCandidate(langs.toList(), isMain)
                        }
                    }
                }
            }
        }
        return best.mapValues { it.value.codes }
    }

    private fun fetchStreamCandidatesMap(): Map<String, List<StreamCandidate>> {
        val map = mutableMapOf<String, MutableList<StreamCandidate>>()
        val request = Request.Builder().url(URL_STREAMS).build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Streams API returned HTTP ${response.code}")
            val body = response.body ?: return emptyMap()
            JsonReader(InputStreamReader(body.byteStream(), Charsets.UTF_8)).use { reader ->
                reader.beginArray()
                while (reader.hasNext()) {
                    var channelId = ""
                    var url = ""
                    var quality = ""
                    var referrer = ""
                    var userAgent = ""
                    val labels = mutableListOf<String>()
                    reader.beginObject()
                    while (reader.hasNext()) {
                        when (reader.nextName()) {
                            "channel" -> channelId = reader.nextStringOrEmpty()
                            "url" -> url = reader.nextStringOrEmpty()
                            "quality" -> quality = reader.nextStringOrEmpty()
                            "referrer", "http_referrer" -> {
                                val v = reader.nextStringOrEmpty()
                                if (v.isNotBlank()) referrer = v
                            }
                            "user_agent" -> userAgent = reader.nextStringOrEmpty()
                            "labels" -> reader.readStringArray(labels)
                            else -> reader.skipValue()
                        }
                    }
                    reader.endObject()
                    val cleanUrl = url.trim()
                    if (channelId.isNotBlank() && BulkCatalogParser.isSafeHttpUrl(cleanUrl)) {
                        val geoBlocked = labels.any { it.contains("geo", ignoreCase = true) }
                        val not247 = labels.any { it.contains("not 24/7", ignoreCase = true) }
                        val priority = IptvOrgLiveApi.computePriorityScore(cleanUrl, quality, geoBlocked, not247)
                        if (referrer.isNotBlank() || userAgent.isNotBlank()) {
                            IptvOrgLiveApi.registerInlineHeaders(cleanUrl, referrer, userAgent)
                        }
                        map.getOrPut(channelId) { mutableListOf() }.add(StreamCandidate(cleanUrl, priority))
                    }
                }
            }
        }
        return map.mapValues { (_, list) ->
            list.distinctBy { it.url }.sortedByDescending { it.priority }
        }
    }

    private fun fetchLogoMap(): Map<String, String> {
        val best = mutableMapOf<String, LogoCandidate>()
        val request = Request.Builder().url(URL_LOGOS).build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyMap()
            val body = response.body ?: return emptyMap()
            JsonReader(InputStreamReader(body.byteStream(), Charsets.UTF_8)).use { reader ->
                reader.beginArray()
                while (reader.hasNext()) {
                    var channelId = ""
                    var url = ""
                    var format = ""
                    var inUse = false
                    reader.beginObject()
                    while (reader.hasNext()) {
                        when (reader.nextName()) {
                            "channel" -> channelId = reader.nextStringOrEmpty()
                            "url" -> url = reader.nextStringOrEmpty()
                            "format" -> format = reader.nextStringOrEmpty().uppercase()
                            "in_use" -> inUse = reader.nextBooleanOrFalse()
                            else -> reader.skipValue()
                        }
                    }
                    reader.endObject()
                    val isSvg = format == "SVG" || url.endsWith(".svg", ignoreCase = true)
                    if (channelId.isNotBlank() && url.startsWith("https://") && !isSvg) {
                        val priority = (if (inUse) 10 else 0) + when (format) {
                            "PNG" -> 4
                            "WEBP" -> 3
                            "JPEG", "JPG" -> 2
                            else -> 1
                        }
                        val existing = best[channelId]
                        if (existing == null || priority > existing.priority) {
                            best[channelId] = LogoCandidate(url, priority)
                        }
                    }
                }
            }
        }
        return best.mapValues { it.value.url }
    }

    private fun inferPrimaryLanguageForCountry(isoCode: String): String = when (isoCode.uppercase()) {
        "BD" -> "Bengali"
        "IN" -> "Hindi"
        "PK" -> "Urdu"
        "SA", "AE", "QA", "KW", "OM", "BH", "EG", "JO", "LB", "IQ", "SY", "YE", "PS", "MA", "DZ", "TN", "LY", "SD" -> "Arabic"
        "TR", "AZ" -> "Turkish"
        "IR", "AF" -> "Persian"
        "JP" -> "Japanese"
        "KR" -> "Korean"
        "CN", "TW", "HK", "MO" -> "Chinese"
        "FR", "BE", "CH", "SN", "CI", "CM" -> "French"
        "ES", "MX", "AR", "CO", "CL", "PE", "VE", "EC", "CU", "DO", "GT", "UY", "PY", "BO" -> "Spanish"
        "BR", "PT", "AO", "MZ" -> "Portuguese"
        "DE", "AT" -> "German"
        "IT" -> "Italian"
        "RU", "BY" -> "Russian"
        "ID" -> "Indonesian"
        "MY", "BN" -> "Malay"
        "TH" -> "Thai"
        "VN" -> "Vietnamese"
        "NP" -> "Nepali"
        "LK" -> "Sinhala"
        "MM" -> "Burmese"
        "KH" -> "Khmer"
        "NL" -> "Dutch"
        "PL" -> "Polish"
        "UA" -> "Ukrainian"
        "GR", "CY" -> "Greek"
        "IL" -> "Hebrew"
        else -> "English"
    }

    private fun detectFormat(url: String): String {
        val lower = url.lowercase().substringBefore('?').substringBefore('#')
        return when {
            lower.contains("youtube.com/") || lower.contains("youtu.be/") -> "YOUTUBE"
            lower.contains(".mpd") -> "DASH"
            lower.endsWith(".mp4") || lower.endsWith(".m4v") -> "MP4"
            lower.contains("/rtp/") || lower.endsWith(".ts") -> "MPEG-TS"
            lower.startsWith("rtsp://") -> "RTSP"
            else -> "HLS"
        }
    }

    private fun extractExtInfAttr(line: String, key: String): String {
        val regex = Regex("""$key="([^"]*)"""", RegexOption.IGNORE_CASE)
        return regex.find(line)?.groupValues?.getOrNull(1)?.trim().orEmpty()
    }

    private fun JsonReader.nextStringOrEmpty(): String =
        if (peek() == JsonToken.NULL) {
            nextNull()
            ""
        } else if (peek() == JsonToken.STRING) {
            nextString()
        } else {
            skipValue()
            ""
        }

    private fun JsonReader.nextBooleanOrFalse(): Boolean =
        if (peek() == JsonToken.BOOLEAN) {
            nextBoolean()
        } else {
            skipValue()
            false
        }

    private fun readUpToChars(reader: java.io.Reader, maxChars: Int): String {
        val sb = StringBuilder(minOf(maxChars, 16_384))
        val chunk = CharArray(4096)
        while (sb.length < maxChars) {
            val toRead = minOf(chunk.size, maxChars - sb.length)
            val n = reader.read(chunk, 0, toRead)
            if (n <= 0) break
            sb.appendRange(chunk, 0, n)
        }
        return sb.toString()
    }

    private fun readUpToBytes(stream: java.io.InputStream, maxBytes: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream(minOf(maxBytes, 4096))
        val chunk = ByteArray(1024)
        var total = 0
        while (total < maxBytes) {
            val toRead = minOf(chunk.size, maxBytes - total)
            val n = stream.read(chunk, 0, toRead)
            if (n <= 0) break
            out.write(chunk, 0, n)
            total += n
        }
        return out.toByteArray()
    }

    private fun JsonReader.readStringArray(out: MutableList<String>) {
        if (peek() != JsonToken.BEGIN_ARRAY) {
            skipValue()
            return
        }
        beginArray()
        while (hasNext()) {
            val v = nextStringOrEmpty()
            if (v.isNotBlank()) out.add(v)
        }
        endArray()
    }
}
