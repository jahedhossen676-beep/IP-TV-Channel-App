package com.example.data.network

import com.example.data.model.EntertainmentDomainHelpers
import com.example.data.model.MediaSourceFormat
import com.example.data.model.PlaybackSourceVerificationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

object VodSourceVerifier {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    suspend fun verifyUrl(rawUrl: String): PlaybackSourceVerificationResult = withContext(Dispatchers.IO) {
        val url = rawUrl.trim()
        if (!EntertainmentDomainHelpers.isSafePlaybackUrl(url)) {
            return@withContext PlaybackSourceVerificationResult(
                url = url,
                isReachable = false,
                isValidVideoSource = false,
                detectedFormat = MediaSourceFormat.OTHER,
                message = "Playback URL must start with http:// or https://"
            )
        }
        if (EntertainmentDomainHelpers.extractYouTubeVideoId(url) != null) {
            return@withContext PlaybackSourceVerificationResult(
                url = url,
                isReachable = true,
                isValidVideoSource = false,
                detectedFormat = MediaSourceFormat.YOUTUBE,
                message = "YouTube links belong in Trailer URL, not Full Movie Playback Source (requires direct .m3u8 / .mpd / .mp4)."
            )
        }

        // First try HEAD, then fallback to tiny byte-range GET to inspect manifest/header
        val headOutcome = runCatching {
            val req = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", USER_AGENT)
                .build()
            client.newCall(req).execute().use { resp ->
                val cType = resp.header("Content-Type").orEmpty()
                resp.code to cType
            }
        }

        val headCode = headOutcome.getOrNull()?.first
        val headContentType = headOutcome.getOrNull()?.second.orEmpty()

        // If HEAD returned 2xx with explicit video/manifest MIME type and we can also probe Range GET
        val rangeOutcome = runCatching {
            val req = Request.Builder()
                .url(url)
                .get()
                .header("Range", "bytes=0-2047")
                .header("User-Agent", USER_AGENT)
                .build()
            client.newCall(req).execute().use { resp ->
                val cType = resp.header("Content-Type").orEmpty()
                val bytes = runCatching {
                    resp.body?.byteStream()?.use { stream ->
                        val buf = ByteArray(2048)
                        val read = stream.read(buf)
                        if (read > 0) String(buf, 0, read, Charsets.UTF_8) else ""
                    }.orEmpty()
                }.getOrDefault("")
                Triple(resp.code, cType, bytes)
            }
        }

        rangeOutcome.fold(
            onSuccess = { (code, cType, prefix) ->
                evaluateProbeResponse(
                    url = url,
                    httpCode = code,
                    contentTypeHeader = cType.ifBlank { headContentType },
                    bodyPrefix = prefix
                )
            },
            onFailure = { err ->
                if (headCode != null && headCode in 200..299) {
                    evaluateProbeResponse(
                        url = url,
                        httpCode = headCode,
                        contentTypeHeader = headContentType,
                        bodyPrefix = ""
                    )
                } else {
                    PlaybackSourceVerificationResult(
                        url = url,
                        isReachable = false,
                        isValidVideoSource = false,
                        httpCode = headCode,
                        detectedFormat = EntertainmentDomainHelpers.detectSourceFormat(url),
                        message = "Connection failed: ${err.localizedMessage ?: "Unreachable"}"
                    )
                }
            }
        )
    }

    internal fun evaluateProbeResponse(
        url: String,
        httpCode: Int,
        contentTypeHeader: String,
        bodyPrefix: String
    ): PlaybackSourceVerificationResult {
        if (EntertainmentDomainHelpers.extractYouTubeVideoId(url) != null) {
            return PlaybackSourceVerificationResult(
                url = url,
                isReachable = true,
                isValidVideoSource = false,
                httpCode = httpCode,
                detectedFormat = MediaSourceFormat.YOUTUBE,
                contentType = contentTypeHeader,
                message = "YouTube URL detected. Keep trailers in Trailer URL; bind direct HLS/DASH/MP4 for Full Movie."
            )
        }
        val urlFmt = EntertainmentDomainHelpers.detectSourceFormat(url)
        val cLower = contentTypeHeader.lowercase()
        val bodyTrim = bodyPrefix.trimStart()
        val bodyLower = bodyTrim.take(512).lowercase()

        if (httpCode !in 200..299 && httpCode != 206) {
            val detail = when (httpCode) {
                401, 403 -> "Access denied (HTTP $httpCode) — signed/expired token or geo-restricted"
                404, 410 -> "Source not found or expired (HTTP $httpCode)"
                else -> "Server returned HTTP $httpCode"
            }
            return PlaybackSourceVerificationResult(
                url = url,
                isReachable = false,
                isValidVideoSource = false,
                httpCode = httpCode,
                detectedFormat = urlFmt,
                contentType = contentTypeHeader,
                message = detail
            )
        }

        val isHtml = cLower.contains("text/html") ||
            bodyLower.startsWith("<!doctype html") ||
            bodyLower.startsWith("<html")
        if (isHtml) {
            return PlaybackSourceVerificationResult(
                url = url,
                isReachable = true,
                isValidVideoSource = false,
                httpCode = httpCode,
                detectedFormat = MediaSourceFormat.OTHER,
                contentType = contentTypeHeader,
                message = "URL returned an HTML webpage instead of a video stream or manifest."
            )
        }

        val detected = when {
            bodyTrim.startsWith("#EXTM3U") || cLower.contains("mpegurl") || urlFmt == MediaSourceFormat.HLS ->
                MediaSourceFormat.HLS
            bodyLower.contains("<mpd") || cLower.contains("dash+xml") || urlFmt == MediaSourceFormat.DASH ->
                MediaSourceFormat.DASH
            cLower.startsWith("video/") || bodyPrefix.contains("ftyp") || urlFmt == MediaSourceFormat.MP4 ->
                MediaSourceFormat.MP4
            cLower.contains("application/octet-stream") && urlFmt != MediaSourceFormat.OTHER ->
                urlFmt
            else -> urlFmt
        }

        val confirmedMedia = detected != MediaSourceFormat.OTHER ||
            cLower.startsWith("video/") ||
            cLower.contains("mpegurl") ||
            cLower.contains("dash+xml") ||
            cLower.contains("octet-stream")

        return PlaybackSourceVerificationResult(
            url = url,
            isReachable = true,
            isValidVideoSource = confirmedMedia,
            httpCode = httpCode,
            detectedFormat = detected,
            contentType = contentTypeHeader,
            message = if (confirmedMedia) {
                "Verified ${detected.label} (HTTP $httpCode)"
            } else {
                "Reachable (HTTP $httpCode), but content type '${contentTypeHeader.ifBlank { "unknown" }}' could not be confirmed as a playable stream."
            }
        )
    }

    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
}
