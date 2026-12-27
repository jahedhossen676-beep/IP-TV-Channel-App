package com.example.data.network

import com.example.data.model.Channel
import com.example.data.model.ChannelStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.concurrent.TimeUnit

enum class DiscoveredStatus(val label: String) {
    WORKING("Working"),
    UNVERIFIED("Unverified"),
    HTTP_404("HTTP 404"),
    HTTP_403("HTTP 403"),
    AUTHORIZATION_REQUIRED("Authorization Required"),
    TEMPORARILY_UNAVAILABLE("Temporarily Unavailable")
}

data class ChannelDiscoveryOutcome(
    val channelId: String,
    val channelName: String,
    val discoveredUrl: String,
    val discoveredFormat: String,
    val discoveredSource: String,
    val status: DiscoveredStatus,
    val reason: String,
    val updatedStatusValue: String,
    val updatedHealthStatus: String,
    val discoveredPlaybackMethod: String = "",
    val discoveredYoutubeChannelId: String = "",
    val discoveredYoutubeVideoId: String = ""
)

data class OfficialDiscoveryReport(
    val totalScanned: Int = 0,
    val verifiedWorkingCount: Int = 0,
    val newlyDiscoveredCount: Int = 0,
    val http404Count: Int = 0,
    val http403Count: Int = 0,
    val authRequiredCount: Int = 0,
    val tempUnavailableCount: Int = 0,
    val unverifiedCount: Int = 0,
    val outcomes: List<ChannelDiscoveryOutcome> = emptyList()
) {
    fun toSummaryString(): String = buildString {
        append("Scanned $totalScanned BD channels: ")
        append("$verifiedWorkingCount Working ($newlyDiscoveredCount newly discovered), ")
        append("$http404Count HTTP 404, ")
        append("$http403Count HTTP 403, ")
        append("$authRequiredCount Auth Required, ")
        append("$tempUnavailableCount Temp Unavailable, ")
        append("$unverifiedCount Unverified.")
    }
}

/**
 * Multi-source Official Broadcaster & Directory Discovery engine.
 * Goes beyond single-source iptv-org streams by inspecting:
 * 1) Official broadcaster websites, /live subpages, and public iframe player pages.
 * 2) Multi-candidate country M3U playlists and backup directory feeds.
 * 3) Existing candidate stream URLs with strict HTTP + HLS/DASH/MP4/MPEG-TS verification.
 *
 * Strictly policy-compliant: never guesses fake URLs, never bypasses HTTP 401/403/451
 * or geo-blocks, and never promotes a stream to Working unless it returns HTTP 200
 * with a valid stream manifest or media bytes.
 */
class OfficialSourceDiscoveryService(
    private val syncService: GlobalChannelSyncService = GlobalChannelSyncService(),
    private val webClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(9, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .applySafeNetworkPolicy(requireHttps = false)
        .build()
) {
    companion object {
        private const val MOBILE_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

        private val STREAM_URL_REGEX = Regex(
            """https?://[^\s"'<>\\)]+?\.(?:m3u8|mpd)(?:[^\s"'<>\\)]*)""",
            RegexOption.IGNORE_CASE
        )
        private val VIDEO_SOURCE_REGEX = Regex(
            """<(?:video|source)[^>]+src\s*=\s*["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        )
        private val HREF_REGEX = Regex(
            """href\s*=\s*["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        )
        private val IFRAME_REGEX = Regex(
            """<iframe[^>]+src\s*=\s*["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        )
        private val YOUTUBE_REGEX = Regex(
            """youtube\.com/(?:embed/|watch\?v=|live/|@|c/|channel/)""",
            RegexOption.IGNORE_CASE
        )
        private val YOUTUBE_VIDEO_EXTRACT_REGEX = Regex(
            """(?:youtube\.com/(?:embed/|watch\?v=|live/)|youtu\.be/)([a-zA-Z0-9_-]{11})""",
            RegexOption.IGNORE_CASE
        )
        private val YOUTUBE_CHANNEL_EXTRACT_REGEX = Regex(
            """youtube\.com/channel/(UC[a-zA-Z0-9_-]{20,26})""",
            RegexOption.IGNORE_CASE
        )

        private val LIVE_PATH_HINTS = listOf("live", "watch", "stream", "player")
        private val ASSET_EXTENSIONS = listOf(".css", ".js", ".png", ".jpg", ".jpeg", ".gif", ".svg", ".webp", ".woff", ".woff2", ".ico", ".pdf")
        private val IGNORED_IFRAME_HOSTS = listOf("youtube.com", "youtu.be", "facebook.com", "googletagmanager.com", "doubleclick.net", "googlesyndication.com")

        fun extractYouTubeCandidates(html: String): List<Pair<String, String>> {
            val normalized = html
                .replace("\\/", "/")
                .replace("\\u002F", "/", ignoreCase = true)
                .replace("&amp;", "&")
            val found = linkedSetOf<Pair<String, String>>()
            YOUTUBE_VIDEO_EXTRACT_REGEX.findAll(normalized).forEach { match ->
                val vid = match.groupValues.getOrNull(1).orEmpty().trim()
                if (vid.length == 11) {
                    found += ("video" to vid)
                }
            }
            YOUTUBE_CHANNEL_EXTRACT_REGEX.findAll(normalized).forEach { match ->
                val cid = match.groupValues.getOrNull(1).orEmpty().trim()
                if (cid.startsWith("UC")) {
                    found += ("channel" to cid)
                }
            }
            return found.toList()
        }

        fun extractPublicStreamCandidates(html: String, baseUrl: String): List<String> {
            val normalized = html
                .replace("\\/", "/")
                .replace("\\u002F", "/", ignoreCase = true)
                .replace("&amp;", "&")
            val discovered = linkedSetOf<String>()
            STREAM_URL_REGEX.findAll(normalized).forEach { match ->
                val raw = match.value.trim().trimEnd(',', ';')
                if (BulkCatalogParser.isSafeHttpUrl(raw)) {
                    discovered += raw
                }
            }
            VIDEO_SOURCE_REGEX.findAll(normalized).forEach { match ->
                val raw = match.groupValues.getOrNull(1).orEmpty().trim()
                val resolved = safeResolveUrl(baseUrl, raw)
                if (resolved.isNotEmpty() &&
                    (resolved.contains(".m3u8", ignoreCase = true) ||
                        resolved.contains(".mpd", ignoreCase = true) ||
                        resolved.contains(".mp4", ignoreCase = true))
                ) {
                    discovered += resolved
                }
            }
            return discovered.toList()
        }

        fun extractLiveSubpages(html: String, baseUrl: String, maxSubpages: Int = 4): List<String> {
            val result = linkedSetOf<String>()
            val baseHost = runCatching { URI(baseUrl).host?.lowercase().orEmpty() }.getOrDefault("")
            HREF_REGEX.findAll(html).forEach { match ->
                val raw = match.groupValues.getOrNull(1).orEmpty().trim()
                val resolved = safeResolveUrl(baseUrl, raw)
                if (resolved.isNotEmpty()) {
                    val lower = resolved.lowercase()
                    val hostMatches = baseHost.isBlank() ||
                        runCatching { URI(resolved).host?.lowercase() == baseHost }.getOrDefault(false)
                    if (hostMatches && LIVE_PATH_HINTS.any { it in lower } && ASSET_EXTENSIONS.none { lower.endsWith(it) }) {
                        result += resolved
                    }
                }
            }
            runCatching {
                val uri = URI(baseUrl)
                val root = "${uri.scheme}://${uri.authority}"
                if (result.size < maxSubpages) result += "$root/live"
                if (result.size < maxSubpages) result += "$root/live-tv"
            }
            return result.take(maxSubpages)
        }

        fun extractPlayerIframes(html: String, baseUrl: String, maxIframes: Int = 3): List<String> {
            val result = linkedSetOf<String>()
            IFRAME_REGEX.findAll(html).forEach { match ->
                val raw = match.groupValues.getOrNull(1).orEmpty().replace("&amp;", "&").trim()
                val resolved = safeResolveUrl(baseUrl, raw)
                if (resolved.isNotEmpty()) {
                    val lower = resolved.lowercase()
                    if (IGNORED_IFRAME_HOSTS.none { it in lower }) {
                        result += resolved
                    }
                }
            }
            return result.take(maxIframes)
        }

        fun safeResolveUrl(baseUrl: String, candidate: String): String {
            val trimmed = candidate.trim()
            if (trimmed.isEmpty() ||
                trimmed.startsWith("javascript:", ignoreCase = true) ||
                trimmed.startsWith("mailto:", ignoreCase = true) ||
                trimmed.startsWith("tel:", ignoreCase = true) ||
                trimmed.startsWith("#") ||
                trimmed.startsWith("data:", ignoreCase = true)
            ) {
                return ""
            }
            val resolved = runCatching { URI(baseUrl).resolve(trimmed).toString() }.getOrNull().orEmpty()
            return if (BulkCatalogParser.isSafeHttpUrl(resolved)) resolved else ""
        }

        fun mapHealthResultToOutcome(
            channel: Channel,
            candidateUrl: String,
            sourceTag: String,
            probe: StreamHealthCheckResult,
            discoveredYoutubeChannelId: String = channel.youtubeChannelId,
            discoveredYoutubeVideoId: String = channel.youtubeVideoId
        ): ChannelDiscoveryOutcome {
            val isYt = probe.detectedFormat.equals("YOUTUBE", ignoreCase = true) ||
                GlobalChannelSyncService.isYouTubeUrl(candidateUrl) ||
                channel.isYouTubeEmbed
            val method = if (isYt) "YOUTUBE_EMBED" else channel.playbackMethod.ifBlank { "DIRECT_HLS" }
            val resolvedVid = discoveredYoutubeVideoId.ifBlank {
                GlobalChannelSyncService.extractYouTubeVideoId(candidateUrl)
            }
            val resolvedCid = discoveredYoutubeChannelId.ifBlank {
                GlobalChannelSyncService.extractYouTubeChannelId(candidateUrl)
            }

            if (probe.isHealthy) {
                return ChannelDiscoveryOutcome(
                    channelId = channel.id,
                    channelName = channel.name,
                    discoveredUrl = candidateUrl,
                    discoveredFormat = probe.detectedFormat.ifBlank { if (isYt) "YOUTUBE" else "HLS" },
                    discoveredSource = sourceTag,
                    status = DiscoveredStatus.WORKING,
                    reason = "Verified HTTP ${probe.httpCode ?: 200} (${probe.responseTimeMs}ms)",
                    updatedStatusValue = ChannelStatus.ACTIVE.value,
                    updatedHealthStatus = "healthy",
                    discoveredPlaybackMethod = method,
                    discoveredYoutubeChannelId = resolvedCid,
                    discoveredYoutubeVideoId = resolvedVid
                )
            }
            return when (probe.statusCategory) {
                "http_404" -> ChannelDiscoveryOutcome(
                    channelId = channel.id,
                    channelName = channel.name,
                    discoveredUrl = candidateUrl,
                    discoveredFormat = channel.streamFormat,
                    discoveredSource = sourceTag,
                    status = DiscoveredStatus.HTTP_404,
                    reason = probe.errorMessage.ifBlank { "HTTP 404 Not Found" },
                    updatedStatusValue = ChannelStatus.BROKEN.value,
                    updatedHealthStatus = "http_404",
                    discoveredPlaybackMethod = if (isYt) "YOUTUBE_EMBED" else "",
                    discoveredYoutubeChannelId = resolvedCid,
                    discoveredYoutubeVideoId = resolvedVid
                )
                "http_403" -> ChannelDiscoveryOutcome(
                    channelId = channel.id,
                    channelName = channel.name,
                    discoveredUrl = candidateUrl,
                    discoveredFormat = channel.streamFormat,
                    discoveredSource = sourceTag,
                    status = DiscoveredStatus.HTTP_403,
                    reason = probe.errorMessage.ifBlank { "HTTP 403 Forbidden" },
                    updatedStatusValue = ChannelStatus.AUTH_REQUIRED.value,
                    updatedHealthStatus = "http_403",
                    discoveredYoutubeChannelId = resolvedCid,
                    discoveredYoutubeVideoId = resolvedVid
                )
                "auth_required" -> ChannelDiscoveryOutcome(
                    channelId = channel.id,
                    channelName = channel.name,
                    discoveredUrl = candidateUrl,
                    discoveredFormat = channel.streamFormat,
                    discoveredSource = sourceTag,
                    status = DiscoveredStatus.AUTHORIZATION_REQUIRED,
                    reason = probe.errorMessage.ifBlank { "Authorization or session token required" },
                    updatedStatusValue = ChannelStatus.AUTH_REQUIRED.value,
                    updatedHealthStatus = "auth_required",
                    discoveredPlaybackMethod = "OFFICIAL_PORTAL",
                    discoveredYoutubeChannelId = resolvedCid,
                    discoveredYoutubeVideoId = resolvedVid
                )
                "invalid_url" -> ChannelDiscoveryOutcome(
                    channelId = channel.id,
                    channelName = channel.name,
                    discoveredUrl = candidateUrl,
                    discoveredFormat = channel.streamFormat,
                    discoveredSource = sourceTag,
                    status = DiscoveredStatus.UNVERIFIED,
                    reason = probe.errorMessage.ifBlank { "Non-stream URL (HTML/invalid)" },
                    updatedStatusValue = ChannelStatus.INVALID_URL.value,
                    updatedHealthStatus = "invalid_url",
                    discoveredYoutubeChannelId = resolvedCid,
                    discoveredYoutubeVideoId = resolvedVid
                )
                else -> ChannelDiscoveryOutcome(
                    channelId = channel.id,
                    channelName = channel.name,
                    discoveredUrl = candidateUrl,
                    discoveredFormat = channel.streamFormat,
                    discoveredSource = sourceTag,
                    status = DiscoveredStatus.TEMPORARILY_UNAVAILABLE,
                    reason = probe.errorMessage.ifBlank { "Stream temporarily unavailable" },
                    updatedStatusValue = ChannelStatus.BROKEN.value,
                    updatedHealthStatus = "broken",
                    discoveredYoutubeChannelId = resolvedCid,
                    discoveredYoutubeVideoId = resolvedVid
                )
            }
        }
    }

    suspend fun discoverOfficialStreams(
        channels: List<Channel>,
        countryCode: String = "BD",
        onProgress: (SyncProgress) -> Unit = {}
    ): OfficialDiscoveryReport = withContext(Dispatchers.IO) {
        onProgress(SyncProgress("Loading multi-source $countryCode playlists..."))
        val playlistBackups = syncService.fetchCountryPlaylistStreams(countryCode)
        val semaphore = Semaphore(6)

        val outcomes = coroutineScope {
            channels.mapIndexed { index, ch ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        if (index % 8 == 0) {
                            onProgress(SyncProgress("Inspecting ${index + 1}/${channels.size}: ${ch.name}...", index + 1))
                        }
                        discoverForChannel(ch, playlistBackups)
                    }
                }
            }.awaitAll()
        }

        val working = outcomes.count { it.status == DiscoveredStatus.WORKING }
        val existingWorkingIds = channels.filter { it.isLivePlayable }.map { it.id }.toSet()
        val newlyDiscovered = outcomes.count { it.status == DiscoveredStatus.WORKING && it.channelId !in existingWorkingIds }

        OfficialDiscoveryReport(
            totalScanned = outcomes.size,
            verifiedWorkingCount = working,
            newlyDiscoveredCount = newlyDiscovered,
            http404Count = outcomes.count { it.status == DiscoveredStatus.HTTP_404 },
            http403Count = outcomes.count { it.status == DiscoveredStatus.HTTP_403 },
            authRequiredCount = outcomes.count { it.status == DiscoveredStatus.AUTHORIZATION_REQUIRED },
            tempUnavailableCount = outcomes.count { it.status == DiscoveredStatus.TEMPORARILY_UNAVAILABLE },
            unverifiedCount = outcomes.count { it.status == DiscoveredStatus.UNVERIFIED },
            outcomes = outcomes
        )
    }

    private suspend fun discoverForChannel(
        channel: Channel,
        playlistBackups: Map<String, List<String>>
    ): ChannelDiscoveryOutcome {
        val candidatePairs = linkedMapOf<String, String>() // url -> sourceTag
        val youtubeCandidates = linkedSetOf<Pair<String, String>>() // ("video"/"channel") -> id

        // 1. Existing channel streamUrl (verify before replacing or if already configured)
        val currentUrl = channel.streamUrl.trim()
        if (BulkCatalogParser.isSafeHttpUrl(currentUrl)) {
            candidatePairs[currentUrl] = channel.source.ifBlank { "existing" }
        }
        if (channel.youtubeVideoId.isNotBlank()) {
            youtubeCandidates += ("video" to channel.youtubeVideoId.trim())
        }
        if (channel.youtubeChannelId.isNotBlank()) {
            youtubeCandidates += ("channel" to channel.youtubeChannelId.trim())
        }

        // 2. Country M3U backup directory URLs
        val matchKey = channel.name.lowercase().replace(Regex("[^a-z0-9]"), "")
        playlistBackups[matchKey].orEmpty().forEach { backupUrl ->
            candidatePairs.putIfAbsent(backupUrl, "public_directory")
        }

        // 3. Official broadcaster website + live subpages + iframe embeds + YouTube Live discovery
        var siteDiagnostic = ""
        val website = channel.officialWebsite.trim()
        if (BulkCatalogParser.isSafeHttpUrl(website)) {
            val (siteStatus, html, finalUrl) = fetchWebText(website)
            if (siteStatus == 200 && html.isNotEmpty()) {
                val pagesToCheck = mutableListOf(finalUrl to html)
                val subpages = extractLiveSubpages(html, finalUrl, maxSubpages = 3)
                subpages.forEach { sub ->
                    val (sc, sh, sf) = fetchWebText(sub, referer = finalUrl)
                    if (sc == 200 && sh.isNotEmpty()) pagesToCheck += (sf to sh)
                }
                val iframes = linkedSetOf<String>()
                var hasYouTubeEmbed = false
                pagesToCheck.forEach { (pageUrl, pageHtml) ->
                    extractPublicStreamCandidates(pageHtml, pageUrl).forEach { streamUrl ->
                        candidatePairs.putIfAbsent(streamUrl, "official_website")
                    }
                    extractYouTubeCandidates(pageHtml).forEach { ytPair ->
                        youtubeCandidates += ytPair
                        hasYouTubeEmbed = true
                    }
                    if (YOUTUBE_REGEX.containsMatchIn(pageHtml)) {
                        hasYouTubeEmbed = true
                    }
                    iframes += extractPlayerIframes(pageHtml, pageUrl, maxIframes = 2)
                }
                iframes.take(3).forEach { ifr ->
                    val (ic, ih, inf) = fetchWebText(ifr, referer = finalUrl)
                    if (ic == 200 && ih.isNotEmpty()) {
                        extractPublicStreamCandidates(ih, inf).forEach { streamUrl ->
                            candidatePairs.putIfAbsent(streamUrl, "official_embed")
                        }
                        extractYouTubeCandidates(ih).forEach { ytPair ->
                            youtubeCandidates += ytPair
                            hasYouTubeEmbed = true
                        }
                    }
                }
                if (candidatePairs.isEmpty() && hasYouTubeEmbed) {
                    siteDiagnostic = "Official website uses YouTube Live embed (no raw HLS/DASH feed published)"
                }
            } else if (siteStatus == 401 || siteStatus == 403) {
                siteDiagnostic = "Official website returned HTTP $siteStatus (protected/restricted access)"
            } else if (siteStatus in 404..599) {
                siteDiagnostic = "Official website returned HTTP $siteStatus"
            }
        }

        val discoveredYtChannelId = youtubeCandidates.firstOrNull { it.first == "channel" }?.second
            ?: channel.youtubeChannelId
        val discoveredYtVideoId = youtubeCandidates.firstOrNull { it.first == "video" }?.second
            ?: channel.youtubeVideoId

        // Include discovered YouTube Live URLs after direct HLS candidates if they aren't already queued
        youtubeCandidates.forEach { (kind, ytId) ->
            val ytUrl = if (kind == "video") {
                "https://www.youtube.com/watch?v=$ytId"
            } else {
                "https://www.youtube.com/channel/$ytId/live"
            }
            candidatePairs.putIfAbsent(ytUrl, "youtube_live")
        }

        if (candidatePairs.isEmpty()) {
            return ChannelDiscoveryOutcome(
                channelId = channel.id,
                channelName = channel.name,
                discoveredUrl = "",
                discoveredFormat = channel.streamFormat,
                discoveredSource = "none",
                status = DiscoveredStatus.UNVERIFIED,
                reason = siteDiagnostic.ifBlank {
                    channel.healthError.ifBlank { "No public HLS/DASH stream published on official source" }
                },
                updatedStatusValue = if (channel.isAuthRequired) ChannelStatus.AUTH_REQUIRED.value else ChannelStatus.PENDING_STREAM.value,
                updatedHealthStatus = if (channel.isAuthRequired) "auth_required" else "unknown",
                discoveredYoutubeChannelId = discoveredYtChannelId,
                discoveredYoutubeVideoId = discoveredYtVideoId
            )
        }

        // Probe candidates in priority order; keep the strongest honest diagnostic if none return HTTP 200
        var bestFailureOutcome: ChannelDiscoveryOutcome? = null
        val referer = website.takeIf { BulkCatalogParser.isSafeHttpUrl(it) }.orEmpty()
        for ((candidateUrl, sourceTag) in candidatePairs.entries.take(6)) {
            val isYt = GlobalChannelSyncService.isYouTubeUrl(candidateUrl)
            val probeFormat = if (isYt) "YOUTUBE" else channel.streamFormat
            val probe = syncService.probeCandidateStream(
                channelId = channel.id,
                channelName = channel.name,
                streamUrl = candidateUrl,
                format = probeFormat,
                referer = referer,
                youtubeChannelId = discoveredYtChannelId,
                youtubeVideoId = if (isYt) {
                    GlobalChannelSyncService.extractYouTubeVideoId(candidateUrl).ifBlank { discoveredYtVideoId }
                } else {
                    discoveredYtVideoId
                }
            )
            val outcome = mapHealthResultToOutcome(
                channel = channel,
                candidateUrl = candidateUrl,
                sourceTag = sourceTag,
                probe = probe,
                discoveredYoutubeChannelId = discoveredYtChannelId,
                discoveredYoutubeVideoId = if (isYt) {
                    GlobalChannelSyncService.extractYouTubeVideoId(candidateUrl).ifBlank { discoveredYtVideoId }
                } else {
                    discoveredYtVideoId
                }
            )
            if (outcome.status == DiscoveredStatus.WORKING) {
                return outcome
            }
            if (bestFailureOutcome == null || outcomePriority(outcome.status) > outcomePriority(bestFailureOutcome.status)) {
                bestFailureOutcome = outcome
            }
        }

        return bestFailureOutcome ?: ChannelDiscoveryOutcome(
            channelId = channel.id,
            channelName = channel.name,
            discoveredUrl = "",
            discoveredFormat = channel.streamFormat,
            discoveredSource = "none",
            status = DiscoveredStatus.UNVERIFIED,
            reason = siteDiagnostic.ifBlank { "No working stream found across checked sources" },
            updatedStatusValue = ChannelStatus.PENDING_STREAM.value,
            updatedHealthStatus = "unknown",
            discoveredYoutubeChannelId = discoveredYtChannelId,
            discoveredYoutubeVideoId = discoveredYtVideoId
        )
    }

    private fun outcomePriority(status: DiscoveredStatus): Int = when (status) {
        DiscoveredStatus.WORKING -> 5
        DiscoveredStatus.AUTHORIZATION_REQUIRED -> 4
        DiscoveredStatus.HTTP_403 -> 3
        DiscoveredStatus.HTTP_404 -> 2
        DiscoveredStatus.TEMPORARILY_UNAVAILABLE -> 1
        DiscoveredStatus.UNVERIFIED -> 0
    }

    private fun fetchWebText(url: String, referer: String = ""): Triple<Int, String, String> {
        return runCatching {
            val builder = Request.Builder()
                .url(url)
                .header("User-Agent", MOBILE_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            if (referer.isNotBlank()) builder.header("Referer", referer)
            webClient.newCall(builder.build()).execute().use { resp ->
                val body = if (resp.isSuccessful) {
                    resp.body?.charStream()?.use { reader ->
                        val maxChars = 262_144
                        val sb = StringBuilder(16_384)
                        val chunk = CharArray(4096)
                        while (sb.length < maxChars) {
                            val toRead = minOf(chunk.size, maxChars - sb.length)
                            val n = reader.read(chunk, 0, toRead)
                            if (n <= 0) break
                            sb.appendRange(chunk, 0, n)
                        }
                        sb.toString()
                    }.orEmpty()
                } else ""
                Triple(resp.code, body, resp.request.url.toString())
            }
        }.getOrElse { Triple(-1, "", url) }
    }
}
