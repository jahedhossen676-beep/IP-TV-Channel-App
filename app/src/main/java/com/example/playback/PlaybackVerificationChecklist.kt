package com.example.playback

import android.os.Build
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class PlaybackCheckStatus(val key: String, val labelBn: String) {
    PENDING("pending", "Pending Device Test"),
    PASSED("passed", "Device Verified"),
    FAILED("failed", "Playback Issue")
}

/**
 * Exact 7 honest verification statuses for YouTube Live channels.
 * WebView page load or onReady() alone NEVER marks a channel as [IN_APP_PLAYBACK_WORKING].
 */
enum class YouTubeVerificationStatus(val key: String, val displayLabel: String) {
    IN_APP_PLAYBACK_WORKING("in_app_working", "IN-APP PLAYBACK WORKING"),
    EXTERNAL_YOUTUBE_ONLY("external_only", "EXTERNAL YOUTUBE ONLY"),
    EMBED_DISABLED("embed_disabled", "EMBED DISABLED"),
    VIDEO_OFFLINE("video_offline", "VIDEO OFFLINE"),
    LOADING_TIMEOUT("loading_timeout", "LOADING TIMEOUT"),
    NETWORK_ERROR("network_error", "NETWORK ERROR"),
    DEVICE_TEST_PENDING("device_test_pending", "DEVICE TEST PENDING");

    companion object {
        fun fromKey(raw: String?): YouTubeVerificationStatus {
            val clean = raw.orEmpty().trim().lowercase()
            return entries.firstOrNull { it.key == clean } ?: DEVICE_TEST_PENDING
        }
    }
}

fun formatYouTubeStateLabel(stateCode: Int?): String = when (stateCode) {
    null -> "None"
    -1 -> "UNSTARTED (-1)"
    0 -> "ENDED (0)"
    1 -> "PLAYING (1)"
    2 -> "PAUSED (2)"
    3 -> "BUFFERING (3)"
    5 -> "CUED (5)"
    else -> "STATE ($stateCode)"
}

/**
 * Strictly derives YouTube verification status from real IFrame callbacks.
 * - Error 101 / 150 / 152 / 153 -> EMBED_DISABLED (no restriction bypass)
 * - Error 100 or ENDED (0) -> VIDEO_OFFLINE
 * - Error -2 -> LOADING_TIMEOUT
 * - Error -1 / -3 / -4 / -5 / HTTP >= 400 / other error -> NETWORK_ERROR
 * - ONLY firstFrameObserved || stateCode == 1 (PLAYING) with no error -> IN_APP_PLAYBACK_WORKING
 * - onReadyFired alone or page loaded -> DEVICE_TEST_PENDING (never fake success!)
 */
fun classifyYouTubeVerificationStatus(
    onReadyFired: Boolean,
    lastStateCode: Int?,
    errorCode: Int?,
    firstFrameObserved: Boolean
): YouTubeVerificationStatus = when {
    errorCode in setOf(101, 150, 152, 153) -> YouTubeVerificationStatus.EMBED_DISABLED
    errorCode == 100 || (lastStateCode == 0 && !firstFrameObserved) -> YouTubeVerificationStatus.VIDEO_OFFLINE
    errorCode == -2 -> YouTubeVerificationStatus.LOADING_TIMEOUT
    errorCode != null -> YouTubeVerificationStatus.NETWORK_ERROR
    firstFrameObserved || lastStateCode == 1 -> YouTubeVerificationStatus.IN_APP_PLAYBACK_WORKING
    onReadyFired -> YouTubeVerificationStatus.DEVICE_TEST_PENDING
    else -> YouTubeVerificationStatus.DEVICE_TEST_PENDING
}

fun currentDeviceModelLabel(): String {
    val manufacturer = Build.MANUFACTURER.orEmpty().trim()
    val model = Build.MODEL.orEmpty().trim()
    val combined = when {
        manufacturer.isBlank() && model.isBlank() -> "Android Device"
        model.startsWith(manufacturer, ignoreCase = true) -> model
        manufacturer.isBlank() -> model
        model.isBlank() -> manufacturer
        else -> "$manufacturer $model"
    }
    return combined.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
}

fun currentAndroidVersionLabel(): String {
    val release = Build.VERSION.RELEASE.orEmpty().trim().ifBlank { "Unknown" }
    return "Android $release (API ${Build.VERSION.SDK_INT})"
}

fun formatQaTestDate(timestampMs: Long = System.currentTimeMillis()): String {
    if (timestampMs <= 0L) return ""
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(timestampMs))
}

/**
 * Per-channel 6-point real Android device playback verification record,
 * plus real YouTube IFrame API callback telemetry (onReady, onStateChange, onError).
 * HTTP 200 manifest probes and WebView page loads alone NEVER mark a channel as verified.
 */
data class PlaybackVerificationChecklist(
    val channelId: String,
    val channelName: String = "",
    val playbackMethod: String = "DIRECT_HLS",
    val videoOk: Boolean? = null,
    val audioOk: Boolean? = null,
    val bufferingOk: Boolean? = null,
    val fullscreenOk: Boolean? = null,
    val rotationOk: Boolean? = null,
    val switchingOk: Boolean? = null,
    val autoFirstFrameObserved: Boolean = false,
    val autoBufferingEvents: Int = 0,
    val autoLastError: String = "",
    val notes: String = "",
    val updatedAtMs: Long = 0L,
    val deviceModel: String = "",
    val androidVersion: String = "",
    val testDate: String = "",
    val errorDetails: String = "",
    val ytOnReadyFired: Boolean = false,
    val ytLastStateCode: Int? = null,
    val ytErrorCode: Int? = null,
    val ytVerificationStatus: String = YouTubeVerificationStatus.DEVICE_TEST_PENDING.key
) {
    val passedChecksCount: Int
        get() = listOf(videoOk, audioOk, bufferingOk, fullscreenOk, rotationOk, switchingOk).count { it == true }

    val failedChecksCount: Int
        get() = listOf(videoOk, audioOk, bufferingOk, fullscreenOk, rotationOk, switchingOk).count { it == false }

    val status: PlaybackCheckStatus
        get() = when {
            failedChecksCount > 0 -> PlaybackCheckStatus.FAILED
            passedChecksCount == 6 -> PlaybackCheckStatus.PASSED
            else -> PlaybackCheckStatus.PENDING
        }

    fun resolvedYouTubeStatus(): YouTubeVerificationStatus {
        val explicit = YouTubeVerificationStatus.fromKey(ytVerificationStatus)
        if (explicit == YouTubeVerificationStatus.EXTERNAL_YOUTUBE_ONLY) {
            return explicit
        }
        // Guard against any fake IN_APP_PLAYBACK_WORKING record without actual video playback evidence
        if (explicit == YouTubeVerificationStatus.IN_APP_PLAYBACK_WORKING &&
            !autoFirstFrameObserved &&
            ytLastStateCode != 1
        ) {
            return YouTubeVerificationStatus.DEVICE_TEST_PENDING
        }
        if (explicit != YouTubeVerificationStatus.DEVICE_TEST_PENDING) {
            return explicit
        }
        return classifyYouTubeVerificationStatus(
            onReadyFired = ytOnReadyFired,
            lastStateCode = ytLastStateCode,
            errorCode = ytErrorCode,
            firstFrameObserved = autoFirstFrameObserved
        )
    }

    fun effectiveErrorSummary(): String =
        errorDetails.trim().ifBlank { autoLastError.trim() }

    fun markAllPassed(nowMs: Long = System.currentTimeMillis()): PlaybackVerificationChecklist = copy(
        videoOk = true,
        audioOk = true,
        bufferingOk = true,
        fullscreenOk = true,
        rotationOk = true,
        switchingOk = true,
        deviceModel = deviceModel.ifBlank { currentDeviceModelLabel() },
        androidVersion = androidVersion.ifBlank { currentAndroidVersionLabel() },
        testDate = testDate.ifBlank { formatQaTestDate(nowMs) },
        updatedAtMs = nowMs
    )
}

object PlaybackChecklistCodec {
    private const val SEP = "\u001F"
    private const val ROW_SEP = "\u001E"

    private fun encodeBool(b: Boolean?): String = when (b) {
        true -> "1"
        false -> "0"
        null -> ""
    }

    private fun decodeBool(raw: String): Boolean? = when (raw) {
        "1", "true" -> true
        "0", "false" -> false
        else -> null
    }

    private fun esc(value: String): String = value
        .replace("\\", "\\\\")
        .replace(SEP, "\\u001f")
        .replace(ROW_SEP, "\\u001e")
        .replace("\n", "\\n")
        .replace("\r", "\\r")

    private fun unesc(value: String): String {
        val sb = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '\\' && i + 1 < value.length) {
                when {
                    value.startsWith("\\u001f", i) -> { sb.append(SEP); i += 6; continue }
                    value.startsWith("\\u001e", i) -> { sb.append(ROW_SEP); i += 6; continue }
                    value[i + 1] == 'n' -> { sb.append('\n'); i += 2; continue }
                    value[i + 1] == 'r' -> { sb.append('\r'); i += 2; continue }
                    value[i + 1] == '\\' -> { sb.append('\\'); i += 2; continue }
                }
            }
            sb.append(ch)
            i++
        }
        return sb.toString()
    }

    fun decodeMap(raw: String?): Map<String, PlaybackVerificationChecklist> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val result = linkedMapOf<String, PlaybackVerificationChecklist>()
            raw.split(ROW_SEP).forEach { row ->
                if (row.isBlank()) return@forEach
                val parts = row.split(SEP)
                if (parts.size < 14) return@forEach
                val id = unesc(parts[0])
                if (id.isBlank()) return@forEach
                result[id] = PlaybackVerificationChecklist(
                    channelId = id,
                    channelName = unesc(parts[1]),
                    playbackMethod = unesc(parts[2]).ifBlank { "DIRECT_HLS" },
                    videoOk = decodeBool(parts[3]),
                    audioOk = decodeBool(parts[4]),
                    bufferingOk = decodeBool(parts[5]),
                    fullscreenOk = decodeBool(parts[6]),
                    rotationOk = decodeBool(parts[7]),
                    switchingOk = decodeBool(parts[8]),
                    autoFirstFrameObserved = parts[9] == "1",
                    autoBufferingEvents = parts[10].toIntOrNull() ?: 0,
                    autoLastError = unesc(parts[11]),
                    notes = unesc(parts[12]),
                    updatedAtMs = parts[13].toLongOrNull() ?: 0L,
                    deviceModel = if (parts.size > 14) unesc(parts[14]) else "",
                    androidVersion = if (parts.size > 15) unesc(parts[15]) else "",
                    testDate = if (parts.size > 16) unesc(parts[16]) else "",
                    errorDetails = if (parts.size > 17) unesc(parts[17]) else "",
                    ytOnReadyFired = if (parts.size > 18) parts[18] == "1" else false,
                    ytLastStateCode = if (parts.size > 19) parts[19].toIntOrNull() else null,
                    ytErrorCode = if (parts.size > 20) parts[20].toIntOrNull() else null,
                    ytVerificationStatus = if (parts.size > 21) {
                        unesc(parts[21]).ifBlank { YouTubeVerificationStatus.DEVICE_TEST_PENDING.key }
                    } else {
                        YouTubeVerificationStatus.DEVICE_TEST_PENDING.key
                    }
                )
            }
            result.toMap()
        }.getOrDefault(emptyMap())
    }

    fun encodeMap(map: Map<String, PlaybackVerificationChecklist>): String {
        return map.values.joinToString(ROW_SEP) { item ->
            listOf(
                esc(item.channelId),
                esc(item.channelName),
                esc(item.playbackMethod),
                encodeBool(item.videoOk),
                encodeBool(item.audioOk),
                encodeBool(item.bufferingOk),
                encodeBool(item.fullscreenOk),
                encodeBool(item.rotationOk),
                encodeBool(item.switchingOk),
                if (item.autoFirstFrameObserved) "1" else "0",
                item.autoBufferingEvents.toString(),
                esc(item.autoLastError),
                esc(item.notes),
                item.updatedAtMs.toString(),
                esc(item.deviceModel),
                esc(item.androidVersion),
                esc(item.testDate),
                esc(item.errorDetails),
                if (item.ytOnReadyFired) "1" else "0",
                item.ytLastStateCode?.toString().orEmpty(),
                item.ytErrorCode?.toString().orEmpty(),
                esc(item.ytVerificationStatus)
            ).joinToString(SEP)
        }
    }
}
