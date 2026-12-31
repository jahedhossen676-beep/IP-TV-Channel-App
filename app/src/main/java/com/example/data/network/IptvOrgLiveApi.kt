package com.example.data.network

import android.content.Context
import android.util.JsonReader
import android.util.JsonToken
import android.util.Log
import com.example.data.model.Channel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

data class IptvOrgStreamEntry(
    val channelId: String,
    val title: String,
    val url: String,
    val quality: String = "",
    val referrer: String = "",
    val userAgent: String = "",
    val geoBlocked: Boolean = false,
    val not247: Boolean = false,
    val priority: Int = 0
) {
    fun buildHeaders(): Map<String, String> {
        val headers = linkedMapOf<String, String>()
        val cleanRef = referrer.trim()
        if (cleanRef.isNotEmpty() && BulkCatalogParser.isSafeHttpUrl(cleanRef)) {
            headers["Referer"] = cleanRef
        }
        val cleanUa = userAgent.trim()
        if (cleanUa.isNotEmpty()) {
            headers["User-Agent"] = cleanUa
        }
        return headers
    }
}

data class IptvOrgIndexSnapshot(
    val byChannelId: Map<String, List<IptvOrgStreamEntry>>,
    val byTitleKey: Map<String, List<IptvOrgStreamEntry>>,
    val headersByUrl: Map<String, Map<String, String>>,
    val totalStreams: Int
)

/**
 * Official open iptv-org Live Stream API client (`https://iptv-org.github.io/api/streams.json`).
 *
 * Why this exists:
 * - Static bundled catalogs go stale when broadcasters rotate HLS URLs.
 * - Hundreds of live streams require specific `Referer` or `User-Agent` headers returned by
 *   `streams.json` (otherwise CDNs reject ExoPlayer with HTTP 403 Forbidden).
 * - Over 2,600 channels publish multiple live mirrors; this registry preserves and ranks every
 *   mirror so `LivePlayerScreen` can automatically fail over when one source fails.
 *
 * Disk-caches the parsed index for 6 hours (`iptv_org_streams_v1.tsv.gz`) so startup stays fast
 * and memory stays low even on 4 GB devices.
 */
object IptvOrgLiveApi {

    private const val TAG = "IptvOrgLiveApi"
    const val STREAMS_API_URL = "https://iptv-org.github.io/api/streams.json"
    private const val CACHE_FILE_NAME = "iptv_org_streams_v1.tsv.gz"
    private const val CACHE_TTL_MS = 6L * 60L * 60L * 1000L

    private val loadMutex = Mutex()

    @Volatile
    private var snapshot: IptvOrgIndexSnapshot? = null

    @Volatile
    private var loadedAtMs: Long = 0L

    @Volatile
    private var loadedFromCache: Boolean = false

    // Extra inline headers captured during GlobalChannelSyncService runs or tests
    private val inlineHeadersByUrl = ConcurrentHashMap<String, Map<String, String>>()

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .applySafeNetworkPolicy(requireHttps = true)
            .build()
    }

    val isLoaded: Boolean
        get() = snapshot != null && (snapshot?.totalStreams ?: 0) > 0

    val loadedStreamCount: Int
        get() = snapshot?.totalStreams ?: 0

    val lastLoadedAtMs: Long
        get() = loadedAtMs

    val lastLoadedFromCache: Boolean
        get() = loadedFromCache

    fun registerInlineHeaders(url: String, referrer: String, userAgent: String) {
        val cleanUrl = url.trim()
        if (!BulkCatalogParser.isSafeHttpUrl(cleanUrl)) return
        val headers = linkedMapOf<String, String>()
        val cleanRef = referrer.trim()
        if (cleanRef.isNotEmpty() && BulkCatalogParser.isSafeHttpUrl(cleanRef)) {
            headers["Referer"] = cleanRef
        }
        val cleanUa = userAgent.trim()
        if (cleanUa.isNotEmpty()) {
            headers["User-Agent"] = cleanUa
        }
        if (headers.isNotEmpty()) {
            inlineHeadersByUrl[cleanUrl] = headers
        }
    }

    fun clearForTesting() {
        snapshot = null
        loadedAtMs = 0L
        inlineHeadersByUrl.clear()
    }

    internal fun setSnapshotForTesting(index: IptvOrgIndexSnapshot) {
        snapshot = index
        loadedAtMs = System.currentTimeMillis()
    }

    /**
     * Fast disk-cache-only load (~15ms, zero network bandwidth) so opening the Live TV player
     * never competes with a ~12MB streams.json download during initial video buffering.
     */
    suspend fun ensureCacheOnlyLoaded(context: Context): Boolean = withContext(Dispatchers.IO) {
        val existing = snapshot
        if (existing != null && existing.totalStreams > 0) return@withContext true
        loadMutex.withLock {
            val recheck = snapshot
            if (recheck != null && recheck.totalStreams > 0) return@withLock true
            val cacheFile = File(context.cacheDir, CACHE_FILE_NAME)
            if (!cacheFile.exists()) return@withLock false
            val cached = runCatching {
                FileInputStream(cacheFile).use { parseCacheTsvGzip(it) }
            }.getOrNull()
            if (cached != null && cached.totalStreams > 0) {
                snapshot = cached
                loadedAtMs = cacheFile.lastModified()
                loadedFromCache = true
                com.example.playback.DeveloperDiagnosticsState.updateIptvApiStatus(
                    lastRefreshMs = loadedAtMs,
                    cachedStreamCount = cached.totalStreams,
                    fromCache = true
                )
                return@withLock true
            }
            false
        }
    }

    suspend fun ensureLoaded(
        context: Context,
        forceRefresh: Boolean = false
    ): Boolean = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existing = snapshot
        if (!forceRefresh && existing != null && existing.totalStreams > 0 && (now - loadedAtMs) < CACHE_TTL_MS) {
            return@withContext true
        }

        loadMutex.withLock {
            val recheckNow = System.currentTimeMillis()
            val recheck = snapshot
            if (!forceRefresh && recheck != null && recheck.totalStreams > 0 && (recheckNow - loadedAtMs) < CACHE_TTL_MS) {
                return@withLock true
            }

            val cacheFile = File(context.cacheDir, CACHE_FILE_NAME)

            // 1. Fast disk cache read if still fresh
            if (!forceRefresh && cacheFile.exists() && (recheckNow - cacheFile.lastModified()) < CACHE_TTL_MS) {
                val cached = runCatching {
                    FileInputStream(cacheFile).use { parseCacheTsvGzip(it) }
                }.onFailure { err ->
                    Log.w(TAG, "Failed to read iptv-org stream cache", err)
                }.getOrNull()
                if (cached != null && cached.totalStreams > 0) {
                    snapshot = cached
                    loadedAtMs = cacheFile.lastModified()
                    loadedFromCache = true
                    com.example.playback.DeveloperDiagnosticsState.updateIptvApiStatus(
                        lastRefreshMs = loadedAtMs,
                        cachedStreamCount = cached.totalStreams,
                        fromCache = true
                    )
                    return@withLock true
                }
            }

            // 2. Live fetch from official iptv-org API
            val fetched = runCatching {
                val request = Request.Builder()
                    .url(STREAMS_API_URL)
                    .header("Accept", "application/json")
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        com.example.playback.DeveloperDiagnosticsState.recordFailedRequest(
                            url = STREAMS_API_URL,
                            httpStatusCode = response.code,
                            errorSummary = "iptv-org API returned HTTP ${response.code}"
                        )
                        error("iptv-org API returned HTTP ${response.code}")
                    }
                    val body = response.body ?: error("Empty iptv-org streams response")
                    val entries = parseStreamsJson(body.byteStream())
                    writeCacheTsvGzip(cacheFile, entries)
                    buildIndex(entries)
                }
            }.onFailure { err ->
                Log.w(TAG, "Unable to refresh official iptv-org streams API", err)
                if (err.message?.contains("HTTP ") != true) {
                    com.example.playback.DeveloperDiagnosticsState.recordFailedRequest(
                        url = STREAMS_API_URL,
                        httpStatusCode = null,
                        errorSummary = err.localizedMessage ?: "iptv-org API unreachable"
                    )
                }
            }.getOrNull()

            if (fetched != null && fetched.totalStreams > 0) {
                snapshot = fetched
                loadedAtMs = System.currentTimeMillis()
                loadedFromCache = false
                com.example.playback.DeveloperDiagnosticsState.updateIptvApiStatus(
                    lastRefreshMs = loadedAtMs,
                    cachedStreamCount = fetched.totalStreams,
                    fromCache = false
                )
                return@withLock true
            }

            // 3. Stale disk cache fallback when offline — preserve actual file mtime so reconnect refreshes properly
            if (cacheFile.exists() && snapshot == null) {
                val stale = runCatching {
                    FileInputStream(cacheFile).use { parseCacheTsvGzip(it) }
                }.getOrNull()
                if (stale != null && stale.totalStreams > 0) {
                    snapshot = stale
                    loadedAtMs = cacheFile.lastModified()
                    loadedFromCache = true
                    com.example.playback.DeveloperDiagnosticsState.updateIptvApiStatus(
                        lastRefreshMs = loadedAtMs,
                        cachedStreamCount = stale.totalStreams,
                        fromCache = true
                    )
                    return@withLock true
                }
            }
            snapshot != null && (snapshot?.totalStreams ?: 0) > 0
        }
    }

    /**
     * Returns all ranked live mirror streams for [channel] from the official iptv-org API,
     * matching by normalized channel ID first and falling back to normalized channel title
     * only when the candidate's country suffix matches [channel.countryCode] (or has no country tag).
     */
    fun resolveMirrorsForChannel(channel: Channel): List<IptvOrgStreamEntry> {
        val current = snapshot ?: return emptyList()
        val idKey = normalizeChannelIdKey(channel.id)
        val byId = if (idKey.isNotEmpty()) current.byChannelId[idKey].orEmpty() else emptyList()
        val titleKey = normalizeTitleKey(channel.name)
        val targetCountry = channel.countryCode.trim().lowercase()
        val byTitle = if (byId.isEmpty() && titleKey.length >= 4) {
            current.byTitleKey[titleKey].orEmpty().filter { entry ->
                val entryCountry = extractCountrySuffix(entry.channelId)
                entryCountry.isEmpty() || targetCountry.isEmpty() || entryCountry == targetCountry
            }
        } else {
            emptyList()
        }
        return (byId + byTitle).distinctBy { it.url.trim().lowercase() }
    }

    /**
     * Returns alternate live mirror streams excluding URLs in [excludedUrls].
     */
    fun findNextMirrors(
        channel: Channel,
        excludedUrls: Set<String>
    ): List<IptvOrgStreamEntry> {
        val excludedNorm = excludedUrls.map { it.trim().lowercase() }.toSet()
        return resolveMirrorsForChannel(channel)
            .filter { it.url.trim().lowercase() !in excludedNorm }
    }

    /**
     * Matches child HLS segment/variant URLs against a registered playlist URL on the same host
     * and clean directory path prefix (ignoring query strings and fragments containing '/').
     */
    fun isSameStreamPrefix(registeredUrl: String, targetUrl: String): Boolean {
        val regHost = safeHost(registeredUrl)
        val targetHost = safeHost(targetUrl)
        if (regHost.isEmpty() || targetHost.isEmpty() || regHost != targetHost) return false
        val cleanRegPath = registeredUrl.substringBefore('?').substringBefore('#')
        val cleanTargetPath = targetUrl.substringBefore('?').substringBefore('#')
        val basePrefix = cleanRegPath.substringBeforeLast('/')
        return basePrefix.length > 12 && cleanTargetPath.startsWith(basePrefix)
    }

    private fun extractCountrySuffix(channelId: String): String {
        val clean = channelId.trim().lowercase()
        val afterDot = clean.substringAfterLast('.', "")
        if (afterDot.length in 2..3 && afterDot.all { it in 'a'..'z' }) return afterDot
        val afterUnderscore = clean.substringAfterLast('_', "")
        return if (clean.startsWith("iptv_") && afterUnderscore.length in 2..3 && afterUnderscore.all { it in 'a'..'z' }) {
            afterUnderscore
        } else {
            ""
        }
    }

    private fun sanitizeHeaderMap(raw: Map<String, String>): Map<String, String> {
        val out = linkedMapOf<String, String>()
        raw.forEach { (k, v) ->
            val cleanKey = k.trim()
            val cleanVal = v.replace("\r", "").replace("\n", "").trim()
            if (cleanKey.isNotEmpty() && cleanVal.isNotEmpty()) {
                out[cleanKey] = cleanVal
            }
        }
        return out
    }

    /**
     * Resolves required `Referer` and/or `User-Agent` HTTP headers for [uriString],
     * matching exact URLs first and then HLS child segment requests under the same
     * host + clean directory prefix.
     */
    fun headersForUri(uriString: String): Map<String, String> {
        val clean = uriString.trim()
        if (!BulkCatalogParser.isSafeHttpUrl(clean)) return emptyMap()

        val inlineExact = inlineHeadersByUrl[clean]
        if (!inlineExact.isNullOrEmpty()) return sanitizeHeaderMap(inlineExact)

        val current = snapshot
        if (current != null) {
            val exact = current.headersByUrl[clean]
            if (!exact.isNullOrEmpty()) return sanitizeHeaderMap(exact)

            val match = current.headersByUrl.entries.firstOrNull { (registeredUrl, _) ->
                isSameStreamPrefix(registeredUrl, clean)
            }
            if (match != null) return sanitizeHeaderMap(match.value)
        }

        val inlinePrefix = inlineHeadersByUrl.entries.firstOrNull { (registeredUrl, _) ->
            isSameStreamPrefix(registeredUrl, clean)
        }
        if (inlinePrefix != null) return sanitizeHeaderMap(inlinePrefix.value)

        return emptyMap()
    }

    fun normalizeChannelIdKey(rawId: String): String {
        val stripped = rawId.trim().removePrefix("iptv_")
        return stripped.lowercase().replace(Regex("[^a-z0-9]"), "")
    }

    fun normalizeTitleKey(rawTitle: String): String =
        rawTitle.trim()
            .replace(Regex("\\s*\\([^)]*\\)\\s*$"), "")
            .lowercase()
            .replace(Regex("[^a-z0-9]"), "")

    fun computePriorityScore(
        url: String,
        quality: String,
        geoBlocked: Boolean,
        not247: Boolean
    ): Int {
        var score = when {
            url.startsWith("https://", ignoreCase = true) && url.contains(".m3u8", ignoreCase = true) -> 40
            url.startsWith("https://", ignoreCase = true) -> 30
            url.contains(".m3u8", ignoreCase = true) -> 22
            else -> 14
        }
        val qNum = Regex("(\\d{3,4})").find(quality)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        score += when {
            qNum >= 1080 -> 12
            qNum >= 720 -> 10
            qNum >= 576 -> 7
            qNum >= 480 -> 5
            qNum >= 360 -> 3
            else -> 0
        }
        if (geoBlocked) score -= 25
        if (not247) score -= 6
        return score
    }

    fun parseStreamsJson(inputStream: InputStream): List<IptvOrgStreamEntry> {
        val entries = ArrayList<IptvOrgStreamEntry>(19_000)
        JsonReader(InputStreamReader(inputStream, Charsets.UTF_8)).use { reader ->
            reader.beginArray()
            while (reader.hasNext()) {
                var channelId = ""
                var title = ""
                var url = ""
                var quality = ""
                var referrer = ""
                var userAgent = ""
                val labels = mutableListOf<String>()

                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "channel" -> channelId = reader.nextStringOrEmpty()
                        "title" -> title = reader.nextStringOrEmpty()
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
                if (cleanUrl.isEmpty() || !BulkCatalogParser.isSafeHttpUrl(cleanUrl)) continue
                val geoBlocked = labels.any { it.contains("geo", ignoreCase = true) }
                val not247 = labels.any { it.contains("not 24/7", ignoreCase = true) }
                val priority = computePriorityScore(cleanUrl, quality, geoBlocked, not247)
                val cleanRef = referrer.trim().takeIf { BulkCatalogParser.isSafeHttpUrl(it) }.orEmpty()
                entries.add(
                    IptvOrgStreamEntry(
                        channelId = channelId.trim(),
                        title = title.trim(),
                        url = cleanUrl,
                        quality = quality.trim(),
                        referrer = cleanRef,
                        userAgent = userAgent.trim().take(280),
                        geoBlocked = geoBlocked,
                        not247 = not247,
                        priority = priority
                    )
                )
            }
            reader.endArray()
        }
        return entries
    }

    fun buildIndex(entries: List<IptvOrgStreamEntry>): IptvOrgIndexSnapshot {
        val byId = HashMap<String, MutableList<IptvOrgStreamEntry>>(10_000)
        val byTitle = HashMap<String, MutableList<IptvOrgStreamEntry>>(8_000)
        val headersByUrl = HashMap<String, Map<String, String>>(2_000)

        for (entry in entries) {
            val idKey = normalizeChannelIdKey(entry.channelId)
            if (idKey.isNotEmpty()) {
                byId.getOrPut(idKey) { ArrayList(2) }.add(entry)
            }
            val titleKey = normalizeTitleKey(entry.title)
            if (titleKey.length >= 4) {
                byTitle.getOrPut(titleKey) { ArrayList(2) }.add(entry)
            }
            val headers = entry.buildHeaders()
            if (headers.isNotEmpty()) {
                headersByUrl[entry.url] = headers
            }
        }

        val sortedById = byId.mapValues { (_, list) ->
            list.distinctBy { it.url.lowercase() }.sortedByDescending { it.priority }
        }
        val sortedByTitle = byTitle.mapValues { (_, list) ->
            list.distinctBy { it.url.lowercase() }.sortedByDescending { it.priority }
        }
        return IptvOrgIndexSnapshot(
            byChannelId = sortedById,
            byTitleKey = sortedByTitle,
            headersByUrl = headersByUrl,
            totalStreams = entries.size
        )
    }

    private fun writeCacheTsvGzip(file: File, entries: List<IptvOrgStreamEntry>) {
        runCatching {
            val temp = File(file.parentFile, "${file.name}.tmp")
            GZIPOutputStream(FileOutputStream(temp)).use { gzip ->
                BufferedWriter(OutputStreamWriter(gzip, Charsets.UTF_8), 32 * 1024).use { writer ->
                    entries.forEach { e ->
                        fun esc(s: String): String = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')
                        writer.write(
                            "${esc(e.channelId)}\t${esc(e.title)}\t${esc(e.url)}\t${esc(e.quality)}\t" +
                                "${esc(e.referrer)}\t${esc(e.userAgent)}\t${if (e.geoBlocked) 1 else 0}\t" +
                                "${if (e.not247) 1 else 0}\t${e.priority}\n"
                        )
                    }
                }
            }
            if (file.exists()) file.delete()
            temp.renameTo(file)
        }.onFailure { err ->
            Log.w(TAG, "Unable to write iptv-org stream cache", err)
        }
    }

    private fun parseCacheTsvGzip(inputStream: InputStream): IptvOrgIndexSnapshot {
        val entries = ArrayList<IptvOrgStreamEntry>(19_000)
        GZIPInputStream(inputStream).use { gzip ->
            BufferedReader(InputStreamReader(gzip, Charsets.UTF_8), 32 * 1024).use { reader ->
                reader.lineSequence().forEach { line ->
                    if (line.isBlank()) return@forEach
                    val p = line.split('\t')
                    if (p.size < 9) return@forEach
                    val url = p[2].trim()
                    if (!BulkCatalogParser.isSafeHttpUrl(url)) return@forEach
                    entries.add(
                        IptvOrgStreamEntry(
                            channelId = p[0],
                            title = p[1],
                            url = url,
                            quality = p[3],
                            referrer = p[4],
                            userAgent = p[5],
                            geoBlocked = p[6] == "1",
                            not247 = p[7] == "1",
                            priority = p[8].toIntOrNull() ?: 0
                        )
                    )
                }
            }
        }
        return buildIndex(entries)
    }

    private fun safeHost(url: String): String =
        runCatching { URI(url).host?.lowercase().orEmpty() }.getOrDefault("")

    private fun JsonReader.nextStringOrEmpty(): String =
        when (peek()) {
            JsonToken.NULL -> {
                nextNull()
                ""
            }
            JsonToken.STRING -> nextString()
            else -> {
                skipValue()
                ""
            }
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
