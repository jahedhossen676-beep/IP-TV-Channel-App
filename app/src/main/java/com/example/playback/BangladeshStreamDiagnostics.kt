package com.example.playback

import com.example.data.model.Channel
import com.example.data.network.BulkCatalogParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap

/**
 * Exact, honest status taxonomy for Bangladesh Live TV directory & diagnostics.
 * HTTP 200 on an `.m3u8` playlist alone NEVER yields [WORKING_LIVE] — real player
 * first-frame confirmation in [PlaybackRuntimeState] is strictly required.
 */
enum class BdDiagnosticStatus(
    val labelEn: String,
    val labelBn: String
) {
    WORKING_LIVE("Working Live", "চলছে (লাইভ)"),
    CONNECTING("Connecting", "সংযোগ হচ্ছে"),
    BUFFERING("Buffering", "বাফার হচ্ছে"),
    AUTHORIZATION_REQUIRED("Authorization Required", "অনুমোদন প্রয়োজন"),
    HTTP_403("HTTP 403", "HTTP 403 (অ্যাক্সেস সীমিত)"),
    HTTP_404("HTTP 404", "HTTP 404 (পাওয়া যায়নি)"),
    TEMPORARILY_UNAVAILABLE("Temporarily Unavailable", "সাময়িকভাবে অনুপলব্ধ"),
    YOUTUBE_AVAILABLE("YouTube Available", "YouTube উপলব্ধ"),
    OFFICIAL_WEBSITE_AVAILABLE("Official Website Available", "অফিসিয়াল ওয়েবসাইটে উপলব্ধ"),
    UNVERIFIED("Unverified", "যাচাই হয়নি")
}

data class ChannelDiagnosticResult(
    val channelId: String,
    val status: BdDiagnosticStatus,
    val httpCode: Int? = null,
    val manifestOk: Boolean = false,
    val segmentOk: Boolean = false,
    val segmentContentType: String = "",
    val isMpegTs: Boolean = false,
    val redirectCount: Int = 0,
    val checkedAtMs: Long = System.currentTimeMillis(),
    val noteBn: String = "",
    val developerDetail: String = ""
) {
    fun isFresh(nowMs: Long, ttlMs: Long = BangladeshStreamDiagnostics.DEFAULT_CACHE_TTL_MS): Boolean =
        (nowMs - checkedAtMs) in 0L..ttlMs
}

data class DiagnosticBatchSummary(
    val totalChecked: Int,
    val deepSegmentVerified: Int,
    val workingLiveCount: Int,
    val authRequiredCount: Int,
    val http403Count: Int,
    val http404Count: Int,
    val tempUnavailableCount: Int,
    val youtubeAvailableCount: Int,
    val officialWebsiteCount: Int,
    val unverifiedCount: Int,
    val fromCacheCount: Int,
    val finishedAtMs: Long = System.currentTimeMillis()
)

internal data class RawHttpFetch(
    val code: Int,
    val finalUrl: String,
    val contentType: String,
    val bodyBytes: ByteArray,
    val redirectCount: Int
)

/**
 * Rate-limited, cached deep-segment diagnostic engine for Bangladesh Live TV channels.
 * Verifies `.m3u8` manifests AND their first real `.ts` / `.m4s` media segment so
 * CloudFront-protected endpoints (like BTV) are NEVER misreported as playable.
 * Never hammers YouTube watch pages and never bypasses authentication/CloudFront.
 */
object BangladeshStreamDiagnostics {

    const val DEFAULT_CACHE_TTL_MS = 10 * 60_000L
    const val PER_HOST_DELAY_MS = 300L
    private const val MAX_REDIRECTS = 5
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 8_000
    private const val MAX_MANIFEST_BYTES = 128 * 1024
    private const val MAX_SEGMENT_SAMPLE_BYTES = 4096

    private val _results = MutableStateFlow<Map<String, ChannelDiagnosticResult>>(emptyMap())
    val results: StateFlow<Map<String, ChannelDiagnosticResult>> = _results.asStateFlow()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _progress = MutableStateFlow(0 to 0)
    val progress: StateFlow<Pair<Int, Int>> = _progress.asStateFlow()

    private val _lastSummary = MutableStateFlow<DiagnosticBatchSummary?>(null)
    val lastSummary: StateFlow<DiagnosticBatchSummary?> = _lastSummary.asStateFlow()

    private val lastHostRequestMs = ConcurrentHashMap<String, Long>()

    fun cachedResultFor(channelId: String, nowMs: Long = System.currentTimeMillis()): ChannelDiagnosticResult? =
        _results.value[channelId]?.takeIf { it.isFresh(nowMs) }

    fun clearCache() {
        _results.value = emptyMap()
        _lastSummary.value = null
        lastHostRequestMs.clear()
    }

    /**
     * Pure helper for testing and runtime classification.
     * Strictly guarantees HTTP 200 alone NEVER marks [BdDiagnosticStatus.WORKING_LIVE].
     */
    fun classifyDeepProbe(
        channel: Channel,
        manifestHttpCode: Int?,
        manifestContentType: String,
        manifestBodySample: String,
        segmentHttpCode: Int? = null,
        segmentContentType: String = "",
        segmentBytes: ByteArray = ByteArray(0),
        redirectCount: Int = 0,
        failureThrowable: Throwable? = null,
        hasOfficialPortal: Boolean = false,
        checkedAtMs: Long = System.currentTimeMillis()
    ): ChannelDiagnosticResult {
        val bodyLower = manifestBodySample.lowercase()
        val isHtml = manifestContentType.contains("text/html", ignoreCase = true) ||
            bodyLower.contains("<!doctype html") ||
            bodyLower.contains("<html")
        val looksLikeLoginGate = isHtml && (
            bodyLower.contains("login") ||
                bodyLower.contains("sign in") ||
                bodyLower.contains("captcha") ||
                bodyLower.contains("unauthorized") ||
                bodyLower.contains("cloudflare")
            )

        if (failureThrowable != null) {
            val status = when (failureThrowable) {
                is SocketTimeoutException, is UnknownHostException, is IOException ->
                    BdDiagnosticStatus.TEMPORARILY_UNAVAILABLE
                else -> BdDiagnosticStatus.UNVERIFIED
            }
            return ChannelDiagnosticResult(
                channelId = channel.id,
                status = status,
                httpCode = manifestHttpCode,
                redirectCount = redirectCount,
                checkedAtMs = checkedAtMs,
                noteBn = when (failureThrowable) {
                    is SocketTimeoutException -> "সার্ভার সময়মতো সাড়া দেয়নি (টাইমআউট)।"
                    is UnknownHostException -> "সার্ভারের ডোমেইন পাওয়া যায়নি (DNS ত্রুটি)।"
                    else -> "নেটওয়ার্ক সংযোগে সাময়িক সমস্যা হয়েছে।"
                },
                developerDetail = "${failureThrowable.javaClass.simpleName}: ${failureThrowable.message.orEmpty()}"
            )
        }

        val mCode = manifestHttpCode
        if (mCode == null) {
            return ChannelDiagnosticResult(
                channelId = channel.id,
                status = when {
                    channel.isYouTubeEmbed || channel.hasOfficialYouTubeChannel -> BdDiagnosticStatus.YOUTUBE_AVAILABLE
                    hasOfficialPortal -> BdDiagnosticStatus.OFFICIAL_WEBSITE_AVAILABLE
                    else -> BdDiagnosticStatus.UNVERIFIED
                },
                checkedAtMs = checkedAtMs,
                noteBn = if (hasOfficialPortal) {
                    "সরাসরি HLS লিংক নেই; অফিসিয়াল ওয়েবসাইট পেজ উপলব্ধ।"
                } else {
                    "কোনো সরাসরি স্ট্রিম লিংক যাচাই করা হয়নি।"
                },
                developerDetail = "no_http_probe"
            )
        }

        if (mCode == 401) {
            return ChannelDiagnosticResult(
                channelId = channel.id,
                status = BdDiagnosticStatus.AUTHORIZATION_REQUIRED,
                httpCode = 401,
                redirectCount = redirectCount,
                checkedAtMs = checkedAtMs,
                noteBn = "ব্রডকাস্টারের অনুমোদিত সেশন/টোকেন প্রয়োজন।",
                developerDetail = "manifest_http=401"
            )
        }
        if (mCode == 403) {
            return ChannelDiagnosticResult(
                channelId = channel.id,
                status = BdDiagnosticStatus.HTTP_403,
                httpCode = 403,
                redirectCount = redirectCount,
                checkedAtMs = checkedAtMs,
                noteBn = "সার্ভার অ্যাক্সেস সীমিত রেখেছে (HTTP 403)।",
                developerDetail = "manifest_http=403"
            )
        }
        if (mCode == 404 || mCode == 410) {
            return ChannelDiagnosticResult(
                channelId = channel.id,
                status = BdDiagnosticStatus.HTTP_404,
                httpCode = mCode,
                redirectCount = redirectCount,
                checkedAtMs = checkedAtMs,
                noteBn = "স্ট্রিমিং লিংকটি বর্তমানে সার্ভারে পাওয়া যাচ্ছে না।",
                developerDetail = "manifest_http=$mCode"
            )
        }
        if (mCode == 429 || mCode in 500..599) {
            return ChannelDiagnosticResult(
                channelId = channel.id,
                status = BdDiagnosticStatus.TEMPORARILY_UNAVAILABLE,
                httpCode = mCode,
                redirectCount = redirectCount,
                checkedAtMs = checkedAtMs,
                noteBn = "চ্যানেলের সার্ভারে সাময়িক সমস্যা চলছে।",
                developerDetail = "manifest_http=$mCode"
            )
        }
        if (looksLikeLoginGate) {
            return ChannelDiagnosticResult(
                channelId = channel.id,
                status = BdDiagnosticStatus.AUTHORIZATION_REQUIRED,
                httpCode = mCode,
                redirectCount = redirectCount,
                checkedAtMs = checkedAtMs,
                noteBn = "লগইন বা সিকিউরিটি যাচাইকরণ পেজ পাওয়া গেছে (সরাসরি স্ট্রিম নয়)।",
                developerDetail = "http=$mCode html_auth_gate=true"
            )
        }

        val isExtM3u = manifestBodySample.trimStart().startsWith("#EXTM3U")
        if (mCode !in 200..299 || !isExtM3u) {
            return ChannelDiagnosticResult(
                channelId = channel.id,
                status = if (hasOfficialPortal) BdDiagnosticStatus.OFFICIAL_WEBSITE_AVAILABLE else BdDiagnosticStatus.UNVERIFIED,
                httpCode = mCode,
                manifestOk = false,
                redirectCount = redirectCount,
                checkedAtMs = checkedAtMs,
                noteBn = "বৈধ HLS প্লেলিস্ট (#EXTM3U) পাওয়া যায়নি।",
                developerDetail = "manifest_http=$mCode extm3u=$isExtM3u ct=$manifestContentType"
            )
        }

        // Manifest is HTTP 200 #EXTM3U — inspect first real segment result!
        if (segmentHttpCode == 401) {
            return ChannelDiagnosticResult(
                channelId = channel.id,
                status = BdDiagnosticStatus.AUTHORIZATION_REQUIRED,
                httpCode = 401,
                manifestOk = true,
                segmentOk = false,
                redirectCount = redirectCount,
                checkedAtMs = checkedAtMs,
                noteBn = "প্লেলিস্ট পাওয়া গেলেও ভিডিও সেগমেন্টে অনুমোদন প্রয়োজন।",
                developerDetail = "manifest=200 segment_http=401"
            )
        }
        if (segmentHttpCode == 403) {
            return ChannelDiagnosticResult(
                channelId = channel.id,
                status = BdDiagnosticStatus.HTTP_403,
                httpCode = 403,
                manifestOk = true,
                segmentOk = false,
                segmentContentType = segmentContentType,
                redirectCount = redirectCount,
                checkedAtMs = checkedAtMs,
                noteBn = "প্লেলিস্ট পাওয়া গেলেও ভিডিও সেগমেন্ট (.ts) CloudFront/সার্ভার দ্বারা HTTP 403 সুরক্ষিত।",
                developerDetail = "manifest=200 segment_http=403 ct=$segmentContentType"
            )
        }
        if (segmentHttpCode == 404 || segmentHttpCode == 410) {
            return ChannelDiagnosticResult(
                channelId = channel.id,
                status = BdDiagnosticStatus.HTTP_404,
                httpCode = segmentHttpCode,
                manifestOk = true,
                segmentOk = false,
                redirectCount = redirectCount,
                checkedAtMs = checkedAtMs,
                noteBn = "প্লেলিস্ট থাকলেও ভিডিও সেগমেন্ট (.ts) পাওয়া যাচ্ছে না।",
                developerDetail = "manifest=200 segment_http=$segmentHttpCode"
            )
        }
        if (segmentHttpCode != null && (segmentHttpCode == 429 || segmentHttpCode in 500..599)) {
            return ChannelDiagnosticResult(
                channelId = channel.id,
                status = BdDiagnosticStatus.TEMPORARILY_UNAVAILABLE,
                httpCode = segmentHttpCode,
                manifestOk = true,
                segmentOk = false,
                redirectCount = redirectCount,
                checkedAtMs = checkedAtMs,
                noteBn = "ভিডিও সেগমেন্ট সার্ভারে সাময়িক সমস্যা।",
                developerDetail = "manifest=200 segment_http=$segmentHttpCode"
            )
        }

        val isMpegTs = looksLikeMpegTsOrFmp4(segmentBytes, segmentContentType)
        val segOk = segmentHttpCode != null && segmentHttpCode in 200..299 && isMpegTs
        // Never declare WORKING_LIVE from HTTP probe alone — real ExoPlayer frame render required!
        return ChannelDiagnosticResult(
            channelId = channel.id,
            status = BdDiagnosticStatus.UNVERIFIED,
            httpCode = segmentHttpCode ?: mCode,
            manifestOk = true,
            segmentOk = segOk,
            segmentContentType = segmentContentType,
            isMpegTs = isMpegTs,
            redirectCount = redirectCount,
            checkedAtMs = checkedAtMs,
            noteBn = if (segOk) {
                "ডিপ সেগমেন্ট (.ts) যাচাই সফল; প্লেয়ারে চালু করে ফ্রেম নিশ্চিত করুন।"
            } else {
                "প্লেলিস্ট পাওয়া গেছে তবে প্রকৃত ভিডিও সেগমেন্ট এখনো নিশ্চিত হয়নি।"
            },
            developerDetail = "manifest=200 segment_http=$segmentHttpCode mpegTs=$isMpegTs ct=$segmentContentType"
        )
    }

    /**
     * Unified status resolver for Directory cards & counts:
     * 1. Live runtime playback state (first-frame verified [PLAYING], [CONNECTING], [BUFFERING])
     * 2. Cached deep-segment diagnostic result
     * 3. Honest static catalog status (never fakes Working Live)
     */
    fun resolveDirectoryStatus(
        channel: Channel,
        runtimeStatus: LivePlaybackStatus?,
        diagnostic: ChannelDiagnosticResult? = null
    ): BdDiagnosticStatus {
        when (runtimeStatus) {
            LivePlaybackStatus.PLAYING -> return BdDiagnosticStatus.WORKING_LIVE
            LivePlaybackStatus.CONNECTING -> return BdDiagnosticStatus.CONNECTING
            LivePlaybackStatus.BUFFERING -> return BdDiagnosticStatus.BUFFERING
            LivePlaybackStatus.YOUTUBE_AVAILABLE -> return BdDiagnosticStatus.YOUTUBE_AVAILABLE
            LivePlaybackStatus.OFFLINE -> if (diagnostic == null) return BdDiagnosticStatus.TEMPORARILY_UNAVAILABLE
            LivePlaybackStatus.STREAM_ERROR -> if (diagnostic == null) return BdDiagnosticStatus.TEMPORARILY_UNAVAILABLE
            null -> Unit
        }
        val spec = OfficialBroadcasterIntegration.findSpec(channel)
        if (diagnostic != null) {
            if (diagnostic.status == BdDiagnosticStatus.UNVERIFIED && diagnostic.segmentOk) {
                return BdDiagnosticStatus.UNVERIFIED
            }
            if (diagnostic.status == BdDiagnosticStatus.UNVERIFIED && channel.hasOfficialYouTubeChannel) {
                return BdDiagnosticStatus.YOUTUBE_AVAILABLE
            }
            return diagnostic.status
        }
        return when {
            channel.isAuthRequired -> {
                if (spec != null && channel.officialWebsite.startsWith("https://www.btvlive.gov.bd/channel/", ignoreCase = true)) {
                    BdDiagnosticStatus.OFFICIAL_WEBSITE_AVAILABLE
                } else {
                    BdDiagnosticStatus.AUTHORIZATION_REQUIRED
                }
            }
            channel.isHttp403 -> BdDiagnosticStatus.HTTP_403
            channel.isHttp404 -> BdDiagnosticStatus.HTTP_404
            channel.isTempUnavailable || channel.isOffline -> BdDiagnosticStatus.TEMPORARILY_UNAVAILABLE
            channel.isYouTubeEmbed -> BdDiagnosticStatus.YOUTUBE_AVAILABLE
            channel.hasOfficialYouTubeChannel && !channel.isLivePlayable -> BdDiagnosticStatus.YOUTUBE_AVAILABLE
            spec != null && !channel.isLivePlayable -> BdDiagnosticStatus.OFFICIAL_WEBSITE_AVAILABLE
            else -> BdDiagnosticStatus.UNVERIFIED
        }
    }

    /**
     * Runs rate-limited, cached deep-segment diagnostics across a list of channels.
     * Avoids spamming YouTube watch pages and respects [DEFAULT_CACHE_TTL_MS].
     */
    suspend fun runBatch(
        channels: List<Channel>,
        forceRefresh: Boolean = false
    ): DiagnosticBatchSummary = withContext(Dispatchers.IO) {
        if (_isRunning.value) {
            return@withContext _lastSummary.value ?: summarize(channels, 0)
        }
        _isRunning.value = true
        val now = System.currentTimeMillis()
        var fromCache = 0
        val updatedMap = _results.value.toMutableMap()
        _progress.value = 0 to channels.size

        try {
            channels.forEachIndexed { idx, ch ->
                val cached = updatedMap[ch.id]
                if (!forceRefresh && cached != null && cached.isFresh(now)) {
                    fromCache++
                } else {
                    val result = runSingleProbe(ch, now)
                    updatedMap[ch.id] = result
                    _results.value = updatedMap.toMap()
                }
                _progress.value = (idx + 1) to channels.size
            }
        } catch (ce: CancellationException) {
            throw ce
        } finally {
            _isRunning.value = false
        }

        val summary = summarize(channels, fromCache)
        _lastSummary.value = summary
        summary
    }

    private fun summarize(channels: List<Channel>, fromCache: Int): DiagnosticBatchSummary {
        val runtime = PlaybackRuntimeState.channelRuntimeStatuses.value
        val diagMap = _results.value
        var working = 0
        var authReq = 0
        var http403 = 0
        var http404 = 0
        var tempUnavail = 0
        var ytAvail = 0
        var websiteAvail = 0
        var unverified = 0
        var deepSegOk = 0

        channels.forEach { ch ->
            val d = diagMap[ch.id]
            if (d?.segmentOk == true) deepSegOk++
            when (resolveDirectoryStatus(ch, runtime[ch.id], d)) {
                BdDiagnosticStatus.WORKING_LIVE -> working++
                BdDiagnosticStatus.AUTHORIZATION_REQUIRED -> authReq++
                BdDiagnosticStatus.HTTP_403 -> http403++
                BdDiagnosticStatus.HTTP_404 -> http404++
                BdDiagnosticStatus.TEMPORARILY_UNAVAILABLE -> tempUnavail++
                BdDiagnosticStatus.YOUTUBE_AVAILABLE -> ytAvail++
                BdDiagnosticStatus.OFFICIAL_WEBSITE_AVAILABLE -> websiteAvail++
                BdDiagnosticStatus.UNVERIFIED,
                BdDiagnosticStatus.CONNECTING,
                BdDiagnosticStatus.BUFFERING -> unverified++
            }
        }
        return DiagnosticBatchSummary(
            totalChecked = channels.size,
            deepSegmentVerified = deepSegOk,
            workingLiveCount = working,
            authRequiredCount = authReq,
            http403Count = http403,
            http404Count = http404,
            tempUnavailableCount = tempUnavail,
            youtubeAvailableCount = ytAvail,
            officialWebsiteCount = websiteAvail,
            unverifiedCount = unverified,
            fromCacheCount = fromCache
        )
    }

    private suspend fun runSingleProbe(channel: Channel, nowMs: Long): ChannelDiagnosticResult {
        val spec = OfficialBroadcasterIntegration.findSpec(channel)
        val hasPortal = spec != null || BulkCatalogParser.isSafeHttpUrl(channel.officialWebsite)
        val rawUrl = channel.streamUrl.trim()
        val isYouTube = channel.isYouTubeEmbed ||
            rawUrl.contains("youtube.com/", ignoreCase = true) ||
            rawUrl.contains("youtu.be/", ignoreCase = true)

        // Never scrape/spam YouTube watch pages from datacenter or background clients
        if (isYouTube) {
            return ChannelDiagnosticResult(
                channelId = channel.id,
                status = BdDiagnosticStatus.YOUTUBE_AVAILABLE,
                checkedAtMs = nowMs,
                noteBn = "অফিসিয়াল YouTube লাইভ সোর্স ম্যাপ করা আছে; প্লেয়ারে চালু করে লাইভ অবস্থা দেখুন।",
                developerDetail = "youtube_source_skipped_anti_bot"
            )
        }

        if (channel.isAuthRequired && rawUrl.isEmpty()) {
            val isDirectBtvPage = channel.officialWebsite.startsWith("https://www.btvlive.gov.bd/channel/", ignoreCase = true)
            return ChannelDiagnosticResult(
                channelId = channel.id,
                status = if (isDirectBtvPage) BdDiagnosticStatus.OFFICIAL_WEBSITE_AVAILABLE else BdDiagnosticStatus.AUTHORIZATION_REQUIRED,
                httpCode = 403,
                checkedAtMs = nowMs,
                noteBn = spec?.integrationNoteBn ?: "ব্রডকাস্টারের অফিসিয়াল পোর্টাল বা অনুমোদিত সেশন লিংক প্রয়োজন।",
                developerDetail = "auth_required_no_public_hls"
            )
        }

        if (!BulkCatalogParser.isSafeHttpUrl(rawUrl)) {
            return classifyDeepProbe(
                channel = channel,
                manifestHttpCode = null,
                manifestContentType = "",
                manifestBodySample = "",
                hasOfficialPortal = hasPortal,
                checkedAtMs = nowMs
            )
        }

        return try {
            val manifestFetch = fetchWithRateLimit(rawUrl, MAX_MANIFEST_BYTES)
            val manifestText = manifestFetch.bodyBytes.toString(Charsets.UTF_8)
            var totalRedirects = manifestFetch.redirectCount

            if (manifestFetch.code !in 200..299 || !manifestText.trimStart().startsWith("#EXTM3U")) {
                return classifyDeepProbe(
                    channel = channel,
                    manifestHttpCode = manifestFetch.code,
                    manifestContentType = manifestFetch.contentType,
                    manifestBodySample = manifestText.take(2048),
                    redirectCount = totalRedirects,
                    hasOfficialPortal = hasPortal,
                    checkedAtMs = nowMs
                )
            }

            // Follow master playlist -> media playlist if needed
            val firstUri = extractFirstPlaylistEntryUri(manifestText, manifestFetch.finalUrl)
            var mediaUrl = manifestFetch.finalUrl
            var mediaText = manifestText
            if (firstUri != null && firstUri.substringBefore('?').endsWith(".m3u8", ignoreCase = true) &&
                BulkCatalogParser.isSafeHttpUrl(firstUri)
            ) {
                val variantFetch = fetchWithRateLimit(firstUri, MAX_MANIFEST_BYTES)
                totalRedirects += variantFetch.redirectCount
                if (variantFetch.code !in 200..299) {
                    return classifyDeepProbe(
                        channel = channel,
                        manifestHttpCode = variantFetch.code,
                        manifestContentType = variantFetch.contentType,
                        manifestBodySample = "",
                        redirectCount = totalRedirects,
                        hasOfficialPortal = hasPortal,
                        checkedAtMs = nowMs
                    )
                }
                mediaUrl = variantFetch.finalUrl
                mediaText = variantFetch.bodyBytes.toString(Charsets.UTF_8)
            }

            val firstSegUrl = extractFirstPlaylistEntryUri(mediaText, mediaUrl)
                ?.takeIf { !it.substringBefore('?').endsWith(".m3u8", ignoreCase = true) && BulkCatalogParser.isSafeHttpUrl(it) }

            if (firstSegUrl == null) {
                return classifyDeepProbe(
                    channel = channel,
                    manifestHttpCode = manifestFetch.code,
                    manifestContentType = manifestFetch.contentType,
                    manifestBodySample = manifestText.take(2048),
                    redirectCount = totalRedirects,
                    hasOfficialPortal = hasPortal,
                    checkedAtMs = nowMs
                )
            }

            val segFetch = fetchWithRateLimit(firstSegUrl, MAX_SEGMENT_SAMPLE_BYTES)
            totalRedirects += segFetch.redirectCount
            classifyDeepProbe(
                channel = channel,
                manifestHttpCode = manifestFetch.code,
                manifestContentType = manifestFetch.contentType,
                manifestBodySample = manifestText.take(2048),
                segmentHttpCode = segFetch.code,
                segmentContentType = segFetch.contentType,
                segmentBytes = segFetch.bodyBytes,
                redirectCount = totalRedirects,
                hasOfficialPortal = hasPortal,
                checkedAtMs = nowMs
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            classifyDeepProbe(
                channel = channel,
                manifestHttpCode = null,
                manifestContentType = "",
                manifestBodySample = "",
                failureThrowable = t,
                hasOfficialPortal = hasPortal,
                checkedAtMs = nowMs
            )
        }
    }

    private suspend fun fetchWithRateLimit(startUrl: String, maxBytes: Int): RawHttpFetch {
        var currentUrl = startUrl
        var redirects = 0
        while (redirects <= MAX_REDIRECTS) {
            val host = runCatching { URI(currentUrl).host?.lowercase().orEmpty() }.getOrDefault("")
            if (host.isNotEmpty()) {
                val now = System.currentTimeMillis()
                val prev = lastHostRequestMs[host] ?: 0L
                val waitMs = PER_HOST_DELAY_MS - (now - prev)
                if (waitMs > 0L) delay(waitMs)
                lastHostRequestMs[host] = System.currentTimeMillis()
            }

            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("Accept", "*/*")
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                )
                OfficialBroadcasterIntegration.headersForStreamUri(currentUrl).forEach { (k, v) ->
                    setRequestProperty(k, v)
                }
            }

            try {
                val code = conn.responseCode
                if (code in setOf(301, 302, 303, 307, 308)) {
                    val loc = conn.getHeaderField("Location").orEmpty().trim()
                    if (loc.isEmpty()) {
                        return RawHttpFetch(code, currentUrl, "", ByteArray(0), redirects)
                    }
                    val resolved = runCatching { URI(currentUrl).resolve(loc).toString() }.getOrDefault("")
                    if (!BulkCatalogParser.isSafeHttpUrl(resolved)) {
                        return RawHttpFetch(code, currentUrl, "", ByteArray(0), redirects)
                    }
                    currentUrl = resolved
                    redirects++
                    continue
                }
                val ct = conn.contentType.orEmpty()
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val bytes = stream?.use { input ->
                    val buf = ByteArray(maxBytes)
                    var readTotal = 0
                    while (readTotal < maxBytes) {
                        val n = input.read(buf, readTotal, maxBytes - readTotal)
                        if (n <= 0) break
                        readTotal += n
                    }
                    buf.copyOf(readTotal)
                } ?: ByteArray(0)
                return RawHttpFetch(code, currentUrl, ct, bytes, redirects)
            } finally {
                conn.disconnect()
            }
        }
        throw IOException("Exceeded max redirects ($MAX_REDIRECTS)")
    }

    internal fun extractFirstPlaylistEntryUri(playlistText: String, baseUrl: String): String? {
        val raw = playlistText.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() && !it.startsWith("#") }
            ?: return null
        return runCatching { URI(baseUrl).resolve(raw).toString() }.getOrNull()
    }

    internal fun looksLikeMpegTsOrFmp4(bytes: ByteArray, contentType: String): Boolean {
        val ctLower = contentType.lowercase()
        if (bytes.size >= 188 && bytes[0] == 0x47.toByte()) {
            return true
        }
        if (bytes.size >= 1024 && bytes[0] == 0x47.toByte()) {
            return true
        }
        if (bytes.size >= 12) {
            // Check fMP4 'ftyp' / 'moof' / 'styp' box signature at bytes 4..7
            val box = String(bytes, 4, 4, Charsets.US_ASCII)
            if (box == "ftyp" || box == "moof" || box == "styp") return true
        }
        // Fallback only when content-type is explicitly video/mp2t or m2ts AND not HTML/XML
        val isErrorMarkup = ctLower.contains("text/html") || ctLower.contains("text/xml") || ctLower.contains("application/xml")
        return !isErrorMarkup && bytes.size >= 1024 &&
            (ctLower.contains("mp2t") || ctLower.contains("m2ts") || ctLower.contains("video/mp4"))
    }
}
