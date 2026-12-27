package com.example.playback

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DeveloperDiagnosticsSnapshot(
    val bundledChannelCount: Int = 0,
    val uniqueChannelCount: Int = 0,
    val playableChannelCount: Int = 0,
    val iptvApiLastRefreshMs: Long = 0L,
    val iptvApiFromCache: Boolean = false,
    val cachedStreamCount: Int = 0,
    val tmdbConfigured: Boolean = false,
    val tmdbLastStatus: String = "Not checked yet",
    val networkStatus: String = "Unknown",
    val playerState: String = "IDLE",
    val playbackError: String = "None",
    val activeChannelName: String = "None",
    val activeStreamSource: String = "None",
    val activeMirrorNumber: Int = 0,
    val totalMirrorsForChannel: Int = 0,
    val lastFailedRequest: String = "None",
    val lastHttpStatusCode: Int? = null,
    val lastFailedAtMs: Long = 0L
) {
    fun formatMirrorLabel(): String = when {
        activeMirrorNumber <= 0 -> "None"
        totalMirrorsForChannel > 0 -> "$activeMirrorNumber / $totalMirrorsForChannel"
        else -> "Mirror $activeMirrorNumber"
    }

    fun formatLastRefreshLabel(): String {
        if (iptvApiLastRefreshMs <= 0L) return "Not refreshed yet"
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(iptvApiLastRefreshMs))
        val origin = if (iptvApiFromCache) "cached" else "live API"
        return "$stamp ($origin)"
    }

    fun formatLastFailedLabel(): String {
        if (lastFailedRequest == "None" && lastHttpStatusCode == null) return "None"
        val codePart = lastHttpStatusCode?.let { "HTTP $it • " }.orEmpty()
        return "$codePart$lastFailedRequest"
    }

    /**
     * Generates a strictly redacted diagnostic summary safe to share or screenshot.
     * Contains zero API keys, tokens, usernames, passwords, or query strings.
     */
    fun toRedactedReport(): String = buildString {
        appendLine("IP TV Channel — Developer Diagnostics (Redacted)")
        appendLine("------------------------------------------------")
        appendLine("Bundled channel records: $bundledChannelCount")
        appendLine("Unique channels (merged): $uniqueChannelCount")
        appendLine("Playable-marked entries: $playableChannelCount")
        appendLine("IPTV API last refresh: ${formatLastRefreshLabel()}")
        appendLine("Cached API stream count: $cachedStreamCount")
        appendLine("TMDB configured: ${if (tmdbConfigured) "Yes (key hidden)" else "No"}")
        appendLine("TMDB connection status: $tmdbLastStatus")
        appendLine("Network status: $networkStatus")
        appendLine("Player state: $playerState")
        appendLine("Active channel: $activeChannelName")
        appendLine("Active stream source: $activeStreamSource")
        appendLine("Active mirror: ${formatMirrorLabel()}")
        appendLine("Playback error: $playbackError")
        appendLine("Last failed request: ${formatLastFailedLabel()}")
    }
}

/**
 * Credential-free process-wide diagnostics store backing the hidden Developer Diagnostics screen.
 * Every URL and error string is scrubbed before being stored so API keys, tokens, passwords,
 * and private playlist credentials can never appear in the UI or exported reports.
 */
object DeveloperDiagnosticsState {

    const val DEV_UNLOCK_TAP_COUNT = 7
    const val MAX_AUTO_RECONNECT_PER_MIRROR = 2
    const val MAX_AUTO_MIRROR_SWITCHES = 6

    private val _snapshot = MutableStateFlow(DeveloperDiagnosticsSnapshot())
    val snapshot: StateFlow<DeveloperDiagnosticsSnapshot> = _snapshot.asStateFlow()

    fun updateCatalogCounts(
        bundledCount: Int? = null,
        uniqueCount: Int? = null,
        playableCount: Int? = null
    ) {
        _snapshot.update { current ->
            current.copy(
                bundledChannelCount = bundledCount?.coerceAtLeast(0) ?: current.bundledChannelCount,
                uniqueChannelCount = uniqueCount?.coerceAtLeast(0) ?: current.uniqueChannelCount,
                playableChannelCount = playableCount?.coerceAtLeast(0) ?: current.playableChannelCount
            )
        }
    }

    fun updateIptvApiStatus(
        lastRefreshMs: Long,
        cachedStreamCount: Int,
        fromCache: Boolean
    ) {
        _snapshot.update { current ->
            current.copy(
                iptvApiLastRefreshMs = lastRefreshMs.coerceAtLeast(0L),
                cachedStreamCount = cachedStreamCount.coerceAtLeast(0),
                iptvApiFromCache = fromCache
            )
        }
    }

    fun updateTmdbStatus(configured: Boolean, status: String) {
        val safeStatus = redactErrorMessage(status).ifBlank {
            if (configured) "Configured (key hidden)" else "Not configured"
        }
        _snapshot.update { current ->
            current.copy(
                tmdbConfigured = configured,
                tmdbLastStatus = safeStatus
            )
        }
    }

    fun updateNetworkStatus(status: String) {
        _snapshot.update { current ->
            current.copy(networkStatus = status.ifBlank { "Unknown" })
        }
    }

    fun updatePlayerTelemetry(
        playerState: String,
        activeChannelName: String = "",
        activeStreamUrl: String = "",
        activeMirrorNumber: Int = 0,
        totalMirrorsForChannel: Int = 0,
        playbackError: String? = null
    ) {
        _snapshot.update { current ->
            current.copy(
                playerState = playerState.ifBlank { "IDLE" },
                activeChannelName = activeChannelName.ifBlank { "None" },
                activeStreamSource = if (activeStreamUrl.isBlank()) "None" else redactSensitiveUrl(activeStreamUrl),
                activeMirrorNumber = activeMirrorNumber.coerceAtLeast(0),
                totalMirrorsForChannel = totalMirrorsForChannel.coerceAtLeast(0),
                playbackError = playbackError?.let { redactErrorMessage(it) }?.ifBlank { "None" } ?: "None"
            )
        }
    }

    fun recordFailedRequest(url: String, httpStatusCode: Int?, errorSummary: String = "") {
        val redactedUrl = when {
            url.isNotBlank() -> redactSensitiveUrl(url)
            errorSummary.isNotBlank() -> redactErrorMessage(errorSummary)
            else -> "Unknown request"
        }
        _snapshot.update { current ->
            current.copy(
                lastFailedRequest = redactedUrl,
                lastHttpStatusCode = httpStatusCode,
                lastFailedAtMs = System.currentTimeMillis()
            )
        }
    }

    fun clearForTesting() {
        _snapshot.value = DeveloperDiagnosticsSnapshot()
    }

    fun canAutoSwitchMirror(autoSwitchesDone: Int, maxSwitches: Int = MAX_AUTO_MIRROR_SWITCHES): Boolean =
        autoSwitchesDone in 0 until maxSwitches

    fun advanceDevUnlockTaps(currentCount: Int, requiredCount: Int = DEV_UNLOCK_TAP_COUNT): Pair<Int, Boolean> {
        val next = (currentCount.coerceAtLeast(0)) + 1
        return if (next >= requiredCount) 0 to true else next to false
    }

    /**
     * Strips userinfo, Xtream credential path segments, query strings, and fragments so only
     * the safe scheme/host/path (or redacted placeholder) is ever surfaced in diagnostics.
     */
    fun redactSensitiveUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "None"
        return runCatching {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase().orEmpty()
            val host = uri.host?.lowercase().orEmpty()
            val rawPath = uri.rawPath.orEmpty()
                .replace(Regex("(/live/|/movie/|/series/)([^/]+)/([^/]+)(/.*)?"), "$1***/***$4")
            val hadQuery = !uri.rawQuery.isNullOrEmpty()
            if (scheme.isNotEmpty() && host.isNotEmpty()) {
                val querySuffix = if (hadQuery) "?***" else ""
                val safePath = rawPath.ifEmpty { "/" }
                "$scheme://$host$safePath$querySuffix"
            } else {
                redactErrorMessage(trimmed.substringBefore('?').substringBefore('#'))
            }
        }.getOrElse {
            redactErrorMessage(trimmed.substringBefore('?').substringBefore('#'))
        }
    }

    fun redactErrorMessage(raw: String): String = raw
        .trim()
        .replace(Regex("(?i)(api_key|token|access_token|password|pass|username|user|sig|signature|auth|key|secret)=([^&\\s\"']+)"), "$1=***")
        .replace(Regex("(?i)Bearer\\s+[A-Za-z0-9._\\-]+"), "Bearer ***")
        .replace(Regex("(?i)(https?://)[^/@\\s]+:[^/@\\s]+@"), "$1***:***@")
        .replace(Regex("(/live/|/movie/|/series/)([^/\\s]+)/([^/\\s]+)(/[^\\s]*)?"), "$1***/***$4")
        .take(220)

    fun detectNetworkStatus(context: Context): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return "Unavailable"
        val active = cm.activeNetwork ?: return "Offline"
        val caps = cm.getNetworkCapabilities(active) ?: return "Offline"
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        if (!hasInternet) return "Offline (No Internet)"
        val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val transport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Connected"
        }
        return if (validated) "$transport (Validated)" else "$transport (Unvalidated)"
    }
}
