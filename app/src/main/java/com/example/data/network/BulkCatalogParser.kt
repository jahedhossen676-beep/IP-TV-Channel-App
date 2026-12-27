package com.example.data.network

import com.example.data.model.Channel
import com.example.data.model.ChannelStatus
import com.example.data.model.DuplicateGroup
import com.example.data.seed.CatalogSeeder
import com.example.data.seed.WorldCountriesCatalog
import java.net.URI
import java.security.MessageDigest

data class ParsedCatalogResult(
    val channels: List<Channel>,
    val totalRows: Int,
    val skippedDuplicatesInInput: Int,
    val invalidRows: Int,
    val sampleDuplicates: List<String>,
    val detectedFormat: String
)

/**
 * Pure-Kotlin scalable parser, URL sanitizer, and deduplicator for bulk CSV/JSON
 * channel metadata imports (no Android framework dependencies so it runs cleanly in JVM tests).
 *
 * Security & Integrity Guarantees:
 * - Only public http:// or https:// URLs pass validation; javascript:, data:, file:,
 *   localhost, loopback, and private RFC1918/link-local addresses are rejected.
 * - Channels without a valid stream URL are NEVER given fake streams; they are saved
 *   strictly as `pending_stream` (Unverified) with `streamVerified = false`.
 * - Deterministic `duplicateKey` and `computeStableChannelId` prevent re-import duplication.
 */
object BulkCatalogParser {

    private val BLOCKED_HOST_LITERALS = setOf("localhost", "127.0.0.1", "0.0.0.0", "::1", "[::1]")
    private val IPV4_PRIVATE_REGEX = Regex(
        """^(10\.\d{1,3}\.\d{1,3}\.\d{1,3}|127\.\d{1,3}\.\d{1,3}\.\d{1,3}|169\.254\.\d{1,3}\.\d{1,3}|192\.168\.\d{1,3}\.\d{1,3}|172\.(1[6-9]|2\d|3[0-1])\.\d{1,3}\.\d{1,3})$"""
    )

    fun isSafeHttpUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > 1000) return false
        val lower = trimmed.lowercase()
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
        return try {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase() ?: return false
            if (scheme != "http" && scheme != "https") return false
            val host = uri.host?.lowercase()?.trim() ?: return false
            if (host.isEmpty()) return false
            if (host in BLOCKED_HOST_LITERALS) return false
            if (host.endsWith(".local") || host.endsWith(".internal")) return false
            if (IPV4_PRIVATE_REGEX.matches(host)) return false
            true
        } catch (_: Exception) {
            false
        }
    }

    fun normalizeCountryCode(raw: String): String {
        val upper = raw.trim().uppercase()
        return if (upper == "UK") "GB" else upper
    }

    fun computeDuplicateKey(countryCode: String, name: String, streamUrl: String): String {
        val cc = normalizeCountryCode(countryCode).ifBlank { "INT" }.lowercase()
        val slugName = name.trim().lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(52)
        val urlPart = streamUrl.trim().lowercase()
            .substringAfter("://", "")
            .substringBefore("?")
            .replace(Regex("[^a-z0-9.]+"), "_")
            .trim('_')
            .take(44)
        return "${cc}__${slugName}__${urlPart}".take(128)
    }

    fun computeStableChannelId(countryCode: String, name: String, streamUrl: String, prefix: String = "imp"): String {
        val cc = normalizeCountryCode(countryCode).ifBlank { "INT" }.lowercase().take(6)
        val slug = name.trim().lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(40)
            .ifBlank { "ch" }
        val hash = sha256Hex("${cc}|${name.trim().lowercase()}|${streamUrl.trim().lowercase()}").take(12)
        return "${prefix}_${cc}_${slug}_${hash}".replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
    }

    fun findDuplicateGroups(channels: List<Channel>): List<DuplicateGroup> {
        val grouped = LinkedHashMap<String, MutableList<Channel>>()
        for (ch in channels) {
            val key = ch.duplicateKey.ifBlank {
                computeDuplicateKey(ch.countryCode, ch.name, ch.streamUrl)
            }
            grouped.getOrPut(key) { mutableListOf() }.add(ch)
        }
        return grouped.entries
            .filter { it.value.size > 1 }
            .map { (key, list) ->
                val sample = list.first()
                DuplicateGroup(
                    duplicateKey = key,
                    displayTitle = sample.name,
                    countryCode = sample.countryCode,
                    channels = list
                )
            }
    }

    /**
     * Lossless metadata merge: preserves valid existing logo, name, country, category, language,
     * network type, description, website, and YouTube identifiers whenever an incoming catalog
     * update contains an empty or blank field.
     */
    fun mergePreservingExistingMetadata(
        existing: Channel,
        incoming: Channel
    ): Channel {
        val existingLogo = existing.logoUrl.trim().takeIf { isSafeHttpUrl(it) }.orEmpty()
        val incomingLogo = incoming.logoUrl.trim().takeIf { isSafeHttpUrl(it) }.orEmpty()
        val mergedLogo = incomingLogo.ifBlank { existingLogo }
        val mergedName = incoming.name.trim().ifBlank { existing.name }
        val mergedNameLower = mergedName.lowercase().take(120)
        val mergedCountryCode = incoming.countryCode.trim().ifBlank { existing.countryCode }
        val mergedCountryName = incoming.countryName.trim().ifBlank { existing.countryName }
        val mergedCountryFlag = incoming.countryFlag.trim().ifBlank { existing.countryFlag }
        val mergedCategory = incoming.category.trim().ifBlank { existing.category }
        val mergedLanguage = incoming.language.trim().ifBlank { existing.language }
        val mergedNetwork = incoming.networkType.trim().ifBlank { existing.networkType }
        val mergedDesc = incoming.description.trim().ifBlank { existing.description }.take(600)
        val mergedWebsite = incoming.officialWebsite.trim().takeIf { isSafeHttpUrl(it) }.orEmpty()
            .ifBlank { existing.officialWebsite.trim().takeIf { isSafeHttpUrl(it) }.orEmpty() }
            .take(300)
        val mergedYtChannel = incoming.youtubeChannelId.trim().ifBlank { existing.youtubeChannelId }.take(64)
        val mergedYtVideo = incoming.youtubeVideoId.trim().ifBlank { existing.youtubeVideoId }.take(32)
        return existing.copy(
            name = mergedName,
            nameLower = mergedNameLower,
            logoUrl = mergedLogo,
            countryCode = mergedCountryCode,
            countryName = mergedCountryName,
            countryFlag = mergedCountryFlag,
            category = mergedCategory,
            language = mergedLanguage,
            networkType = mergedNetwork,
            description = mergedDesc,
            officialWebsite = mergedWebsite,
            youtubeChannelId = mergedYtChannel,
            youtubeVideoId = mergedYtVideo
        )
    }

    /**
     * Backfills ONLY missing/blank metadata fields (logo, website, language, description,
     * YouTube IDs) from [fallback] into [primary], keeping all non-blank fields of [primary]
     * completely intact.
     */
    fun backfillMissingMetadata(primary: Channel, fallback: Channel): Channel {
        val primaryLogo = primary.logoUrl.trim()
        val fallbackLogo = fallback.logoUrl.trim().takeIf { isSafeHttpUrl(it) }.orEmpty()
        val primarySite = primary.officialWebsite.trim()
        val fallbackSite = fallback.officialWebsite.trim().takeIf { isSafeHttpUrl(it) }.orEmpty()
        val needLogo = primaryLogo.isBlank() && fallbackLogo.isNotBlank()
        val needSite = primarySite.isBlank() && fallbackSite.isNotBlank()
        val needLang = primary.language.isBlank() && fallback.language.isNotBlank()
        val needDesc = primary.description.isBlank() && fallback.description.isNotBlank()
        val needYtCh = primary.youtubeChannelId.isBlank() && fallback.youtubeChannelId.isNotBlank()
        val needYtVid = primary.youtubeVideoId.isBlank() && fallback.youtubeVideoId.isNotBlank()
        if (!needLogo && !needSite && !needLang && !needDesc && !needYtCh && !needYtVid) {
            return primary
        }
        return primary.copy(
            logoUrl = if (needLogo) fallbackLogo else primary.logoUrl,
            officialWebsite = if (needSite) fallbackSite else primary.officialWebsite,
            language = if (needLang) fallback.language else primary.language,
            description = if (needDesc) fallback.description else primary.description,
            youtubeChannelId = if (needYtCh) fallback.youtubeChannelId else primary.youtubeChannelId,
            youtubeVideoId = if (needYtVid) fallback.youtubeVideoId else primary.youtubeVideoId
        )
    }

    fun parseAuto(rawText: String, maxRows: Int = 10_000): Result<ParsedCatalogResult> = runCatching {
        val trimmed = rawText.trim().removePrefix("\uFEFF")
        require(trimmed.isNotEmpty()) { "Please paste CSV or JSON channel data." }
        if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
            parseJson(trimmed, maxRows)
        } else {
            parseCsv(trimmed, maxRows)
        }
    }

    fun parseCsv(rawCsv: String, maxRows: Int = 10_000): ParsedCatalogResult {
        val rows = parseRfc4180Csv(rawCsv.removePrefix("\uFEFF"))
        require(rows.size >= 2) { "CSV must include a header row and at least one channel row." }
        val headers = rows.first().map { it.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_") }
        require(headers.any { it in setOf("name", "channel_name", "title", "channel") }) {
            "CSV header must contain a 'name' or 'channel_name' column."
        }

        val channels = mutableListOf<Channel>()
        val seenKeys = mutableSetOf<String>()
        val sampleDups = mutableListOf<String>()
        var invalidRows = 0
        var dupCount = 0

        for (i in 1 until rows.size) {
            if (channels.size >= maxRows) break
            val row = rows[i]
            if (row.all { it.isBlank() }) continue
            val map = LinkedHashMap<String, String>()
            headers.forEachIndexed { colIdx, key ->
                if (key.isNotBlank() && colIdx < row.size) {
                    map[key] = row[colIdx].trim()
                }
            }
            val built = buildChannelFromMap(map, source = "csv")
            if (built == null) {
                invalidRows++
                continue
            }
            if (!seenKeys.add(built.duplicateKey)) {
                dupCount++
                if (sampleDups.size < 10) sampleDups += "${built.name} (${built.countryCode})"
                continue
            }
            channels += built
        }

        return ParsedCatalogResult(
            channels = channels,
            totalRows = rows.size - 1,
            skippedDuplicatesInInput = dupCount,
            invalidRows = invalidRows,
            sampleDuplicates = sampleDups,
            detectedFormat = "CSV"
        )
    }

    fun parseJson(rawJson: String, maxRows: Int = 10_000): ParsedCatalogResult {
        val objects = extractJsonObjects(rawJson.removePrefix("\uFEFF"))
        require(objects.isNotEmpty()) { "No valid JSON channel objects found." }

        val channels = mutableListOf<Channel>()
        val seenKeys = mutableSetOf<String>()
        val sampleDups = mutableListOf<String>()
        var invalidRows = 0
        var dupCount = 0

        for (obj in objects) {
            if (channels.size >= maxRows) break
            val normalizedMap = LinkedHashMap<String, String>()
            obj.forEach { (k, v) ->
                normalizedMap[k.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_")] = v.trim()
            }
            val built = buildChannelFromMap(normalizedMap, source = "json")
            if (built == null) {
                invalidRows++
                continue
            }
            if (!seenKeys.add(built.duplicateKey)) {
                dupCount++
                if (sampleDups.size < 10) sampleDups += "${built.name} (${built.countryCode})"
                continue
            }
            channels += built
        }

        return ParsedCatalogResult(
            channels = channels,
            totalRows = objects.size,
            skippedDuplicatesInInput = dupCount,
            invalidRows = invalidRows,
            sampleDuplicates = sampleDups,
            detectedFormat = "JSON"
        )
    }

    private fun buildChannelFromMap(map: Map<String, String>, source: String): Channel? {
        fun pick(vararg keys: String): String =
            keys.firstNotNullOfOrNull { k -> map[k]?.takeIf { it.isNotBlank() } }?.trim().orEmpty()

        val name = pick("name", "channel_name", "title", "channel").take(120)
        if (name.isBlank()) return null

        val rawCountry = pick("country_code", "countrycode", "iso", "country").ifBlank { "INT" }
        val countryObj = WorldCountriesCatalog.findByCode(normalizeCountryCode(rawCountry))
            ?: WorldCountriesCatalog.allCountries.firstOrNull {
                it.name.equals(rawCountry, ignoreCase = true)
            }
        val code = countryObj?.code ?: normalizeCountryCode(rawCountry).take(10).ifBlank { "INT" }
        val countryName = pick("country_name", "countryname").ifBlank { countryObj?.name ?: code }.take(80)
        val countryFlag = countryObj?.flagEmoji ?: WorldCountriesCatalog.isoToFlagEmoji(code)

        val rawCat = pick("category", "genre", "group", "group_title").ifBlank { "International TV" }
        val category = CatalogSeeder.normalizeCategoryName(rawCat).take(60)
        val language = pick("language", "lang").ifBlank { "English" }.take(60)
        val networkType = pick("network_type", "networktype", "network").ifBlank { "Public" }.take(40)
        val description = pick("description", "desc", "summary", "about").take(600)

        val rawLogo = pick("logo", "logo_url", "logourl", "tvg_logo")
        val safeLogo = if (isSafeHttpUrl(rawLogo)) rawLogo.take(1000) else ""

        val rawWebsite = pick("website", "official_website", "officialwebsite", "url_website")
        val safeWebsite = if (isSafeHttpUrl(rawWebsite)) rawWebsite.take(300) else ""

        val rawStream = pick("stream_url", "streamurl", "stream", "url", "m3u8")
        val hasSafeStream = isSafeHttpUrl(rawStream)
        val finalStreamUrl = if (hasSafeStream) rawStream.take(1000) else ""

        val rawStatus = pick("status", "stream_status", "streamstatus").lowercase()
        val finalStatus = when {
            rawStatus == ChannelStatus.DISABLED.value -> ChannelStatus.DISABLED.value
            rawStatus == ChannelStatus.BROKEN.value -> ChannelStatus.BROKEN.value
            rawStatus == ChannelStatus.AUTH_REQUIRED.value -> ChannelStatus.AUTH_REQUIRED.value
            rawStatus == ChannelStatus.INVALID_URL.value -> ChannelStatus.INVALID_URL.value
            hasSafeStream && (rawStatus.isBlank() || rawStatus == ChannelStatus.ACTIVE.value || rawStatus == "live" || rawStatus == "verified") ->
                ChannelStatus.ACTIVE.value
            else -> ChannelStatus.PENDING_STREAM.value
        }

        val cleanStreamLower = finalStreamUrl.lowercase().substringBefore('?').substringBefore('#')
        val ytChannelId = pick("youtube_channel_id", "youtubechannelid").take(64)
        val ytVideoId = pick("youtube_video_id", "youtubevideoid").take(32)
        val rawMethod = pick("playback_method", "playbackmethod").uppercase()
        val looksLikeYouTube = rawMethod == "YOUTUBE_EMBED" ||
            ytChannelId.isNotBlank() ||
            ytVideoId.isNotBlank() ||
            cleanStreamLower.contains("youtube.com/") ||
            cleanStreamLower.contains("youtu.be/")
        val effectivePlaybackMethod = when {
            looksLikeYouTube -> "YOUTUBE_EMBED"
            rawMethod == "OFFICIAL_PORTAL" -> "OFFICIAL_PORTAL"
            else -> "DIRECT_HLS"
        }

        val streamFormat = pick("format", "stream_format", "streamformat").uppercase().let {
            when {
                looksLikeYouTube -> "YOUTUBE"
                it in setOf("HLS", "DASH", "MP4", "MPEG-TS", "RTSP", "YOUTUBE", "OTHER") -> it
                cleanStreamLower.contains(".mpd") -> "DASH"
                cleanStreamLower.endsWith(".mp4") || cleanStreamLower.endsWith(".m4v") -> "MP4"
                cleanStreamLower.contains("/rtp/") || cleanStreamLower.endsWith(".ts") -> "MPEG-TS"
                finalStreamUrl.startsWith("rtsp://", ignoreCase = true) -> "RTSP"
                else -> "HLS"
            }
        }

        val rawHealth = pick("health_status", "healthstatus").lowercase()
        val safeHealth = if (rawHealth in setOf(
                "unknown", "healthy", "broken", "http_404", "http_403",
                "auth_required", "invalid_url", "metadata_only", "region_restricted",
                "vod_offline", "embed_disabled", "unsupported_format", "decoder_error"
            )
        ) rawHealth else "unknown"

        val parsedVerified = pick("stream_verified", "streamverified").equals("true", ignoreCase = true) &&
            finalStatus == ChannelStatus.ACTIVE.value &&
            (hasSafeStream || (looksLikeYouTube && (ytVideoId.isNotBlank() || ytChannelId.isNotBlank())))

        val accessType = pick("access_type", "accesstype").ifBlank { "Free" }.take(40)
        val playbackType = pick("playback_type", "playbacktype").ifBlank { "Live Stream" }.take(40)

        val dupKey = computeDuplicateKey(code, name, finalStreamUrl)
        val explicitId = pick("id", "channel_id", "channelid")
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            .take(120)
        val docId = explicitId.ifBlank { computeStableChannelId(code, name, finalStreamUrl, prefix = source) }

        val effectiveDescription = description.ifBlank {
            buildString {
                append(countryName)
                append(" • $category")
                append(" • $language")
            }.take(240)
        }

        return Channel(
            id = docId,
            name = name,
            logoUrl = safeLogo,
            countryCode = code,
            countryName = countryName,
            countryFlag = countryFlag,
            category = category,
            language = language,
            networkType = networkType,
            description = effectiveDescription,
            officialWebsite = safeWebsite,
            streamUrl = finalStreamUrl,
            streamFormat = streamFormat,
            playbackMethod = effectivePlaybackMethod,
            youtubeChannelId = ytChannelId,
            youtubeVideoId = ytVideoId,
            status = finalStatus,
            healthStatus = safeHealth,
            source = pick("source").ifBlank { source }.take(40),
            nameLower = name.lowercase(),
            duplicateKey = dupKey,
            streamVerified = parsedVerified,
            accessType = accessType,
            playbackType = playbackType
        )
    }

    private fun parseRfc4180Csv(input: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < input.length) {
            val c = input[i]
            when {
                inQuotes -> {
                    if (c == '"') {
                        if (i + 1 < input.length && input[i + 1] == '"') {
                            field.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        field.append(c)
                    }
                }
                c == '"' -> inQuotes = true
                c == ',' -> {
                    currentRow.add(field.toString())
                    field.setLength(0)
                }
                c == '\n' || c == '\r' -> {
                    if (c == '\r' && i + 1 < input.length && input[i + 1] == '\n') i++
                    currentRow.add(field.toString())
                    field.setLength(0)
                    if (currentRow.any { it.isNotBlank() }) rows.add(currentRow)
                    currentRow = mutableListOf()
                }
                else -> field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            if (currentRow.any { it.isNotBlank() }) rows.add(currentRow)
        }
        return rows
    }

    /**
     * Minimal, zero-dependency JSON parser supporting either a root array of channel objects
     * `[ {...}, {...} ]` or an envelope object `{ "channels": [ {...}, ... ] }`.
     */
    private fun extractJsonObjects(input: String): List<Map<String, String>> {
        val parser = SimpleJsonReader(input)
        return parser.readChannelArray()
    }

    private class SimpleJsonReader(private val s: String) {
        private var pos = 0

        fun readChannelArray(): List<Map<String, String>> {
            skipWs()
            if (pos >= s.length) return emptyList()
            return when (s[pos]) {
                '[' -> readArray()
                '{' -> {
                    pos++
                    val result = mutableListOf<Map<String, String>>()
                    while (pos < s.length) {
                        skipWs()
                        if (pos >= s.length) break
                        if (s[pos] == '}') {
                            pos++
                            break
                        }
                        if (s[pos] == ',') {
                            pos++
                            continue
                        }
                        val key = readString()
                        skipWs()
                        if (pos < s.length && s[pos] == ':') pos++
                        skipWs()
                        if (pos < s.length && s[pos] == '[' &&
                            key.lowercase() in setOf("channels", "data", "items", "records", "results")
                        ) {
                            result.addAll(readArray())
                        } else {
                            skipValue()
                        }
                    }
                    result
                }
                else -> error("JSON must start with '[' or '{'.")
            }
        }

        private fun readArray(): List<Map<String, String>> {
            val out = mutableListOf<Map<String, String>>()
            if (pos < s.length && s[pos] == '[') pos++
            while (pos < s.length) {
                skipWs()
                if (pos >= s.length) break
                if (s[pos] == ']') {
                    pos++
                    break
                }
                if (s[pos] == ',') {
                    pos++
                    continue
                }
                if (s[pos] == '{') {
                    out.add(readObject())
                } else {
                    skipValue()
                }
            }
            return out
        }

        private fun readObject(): Map<String, String> {
            val map = LinkedHashMap<String, String>()
            if (pos < s.length && s[pos] == '{') pos++
            while (pos < s.length) {
                skipWs()
                if (pos >= s.length) break
                if (s[pos] == '}') {
                    pos++
                    break
                }
                if (s[pos] == ',') {
                    pos++
                    continue
                }
                val key = readString()
                skipWs()
                if (pos < s.length && s[pos] == ':') pos++
                skipWs()
                val value = readScalarAsString()
                if (key.isNotBlank()) map[key] = value
            }
            return map
        }

        private fun readScalarAsString(): String {
            skipWs()
            if (pos >= s.length) return ""
            return when (s[pos]) {
                '"' -> readString()
                '{', '[' -> {
                    skipValue()
                    ""
                }
                else -> {
                    val start = pos
                    while (pos < s.length && s[pos] !in charArrayOf(',', '}', ']')) pos++
                    val raw = s.substring(start, pos).trim()
                    if (raw == "null") "" else raw
                }
            }
        }

        private fun readString(): String {
            skipWs()
            if (pos >= s.length || s[pos] != '"') {
                val start = pos
                while (pos < s.length && s[pos] !in charArrayOf(':', ',', '}', ']')) pos++
                return s.substring(start, pos).trim()
            }
            pos++ // skip opening quote
            val sb = StringBuilder()
            while (pos < s.length) {
                val c = s[pos++]
                when {
                    c == '"' -> return sb.toString()
                    c == '\\' && pos < s.length -> {
                        when (val esc = s[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> if (pos + 4 <= s.length) {
                                val hex = s.substring(pos, pos + 4)
                                hex.toIntOrNull(16)?.let { sb.append(it.toChar()) }
                                pos += 4
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(c)
                }
            }
            return sb.toString()
        }

        private fun skipValue() {
            skipWs()
            if (pos >= s.length) return
            when (s[pos]) {
                '"' -> readString()
                '{' -> {
                    pos++
                    var depth = 1
                    while (pos < s.length && depth > 0) {
                        when (s[pos]) {
                            '"' -> readString()
                            '{' -> { depth++; pos++ }
                            '}' -> { depth--; pos++ }
                            else -> pos++
                        }
                    }
                }
                '[' -> {
                    pos++
                    var depth = 1
                    while (pos < s.length && depth > 0) {
                        when (s[pos]) {
                            '"' -> readString()
                            '[' -> { depth++; pos++ }
                            ']' -> { depth--; pos++ }
                            else -> pos++
                        }
                    }
                }
                else -> {
                    while (pos < s.length && s[pos] !in charArrayOf(',', '}', ']')) pos++
                }
            }
        }

        private fun skipWs() {
            while (pos < s.length && s[pos].isWhitespace()) pos++
        }
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
