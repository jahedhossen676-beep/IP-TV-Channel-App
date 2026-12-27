package com.example.data.repository

import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class FirestoreQuotaStatus(
    val isPaused: Boolean = false,
    val pausedAtMs: Long = 0L,
    val nextRetryAfterMs: Long = 0L,
    val lastOperation: String = "",
    val lastReason: String = "",
    val hitCount: Int = 0,
    val sessionReadCount: Long = 0L,
    val lastReadAtMs: Long = 0L
) {
    fun nextRetryFormattedUtc(): String {
        if (nextRetryAfterMs <= 0L) return ""
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date(nextRetryAfterMs))
    }

    fun remainingDurationLabel(nowMs: Long = System.currentTimeMillis()): String {
        if (!isPaused || nextRetryAfterMs <= nowMs) return "ready to retry"
        val diffMins = ((nextRetryAfterMs - nowMs) + 59_999L) / 60_000L
        val hours = diffMins / 60L
        val mins = diffMins % 60L
        return if (hours > 0L) "${hours}h ${mins}m" else "${mins}m"
    }

    fun userFriendlyMessage(nowMs: Long = System.currentTimeMillis()): String {
        if (!isPaused) return ""
        val wait = remainingDurationLabel(nowMs)
        val resetUtc = nextRetryFormattedUtc()
        return "Cloud sync paused safely: daily Firestore free-tier quota reached (RESOURCE_EXHAUSTED). " +
            "Offline cache & bundled catalog are active. Next safe sync window: $resetUtc (~$wait)."
    }
}

/**
 * Shared circuit-breaker protecting the app from hammering Firestore after
 * `RESOURCE_EXHAUSTED` (free-tier daily read/write limit). It never bypasses
 * quotas — instead it pauses remote calls until the daily reset window (08:00 UTC /
 * midnight Pacific Time) so cached & bundled data continue working cleanly.
 */
object FirestoreQuotaGuard {

    @Volatile
    internal var clockMs: () -> Long = { System.currentTimeMillis() }

    private val _status = MutableStateFlow(FirestoreQuotaStatus())
    val status: StateFlow<FirestoreQuotaStatus> = _status.asStateFlow()

    fun isQuotaExceededError(throwable: Throwable?): Boolean {
        if (throwable == null) return false
        return generateSequence(throwable) { it.cause }
            .take(10)
            .any { t ->
                val isFirestoreCode = t is FirebaseFirestoreException &&
                    t.code == FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED
                val msg = t.message.orEmpty()
                isFirestoreCode ||
                    msg.contains("RESOURCE_EXHAUSTED", ignoreCase = true) ||
                    msg.contains("Quota limit exceeded", ignoreCase = true) ||
                    msg.contains("Quota exceeded", ignoreCase = true) ||
                    msg.contains("Free daily read units", ignoreCase = true)
            }
    }

    /**
     * Firestore free-tier daily quotas reset at midnight Pacific Time (~08:00 UTC standard time).
     * Never returns a past timestamp; always moves to the next upcoming reset boundary.
     */
    fun computeNextQuotaResetEpochMs(nowMs: Long): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.timeInMillis = nowMs
        cal.set(Calendar.HOUR_OF_DAY, 8)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        if (cal.timeInMillis <= nowMs + 60_000L) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    @Synchronized
    fun recordReads(readCount: Int, operation: String = "") {
        if (readCount <= 0) return
        val cur = _status.value
        _status.value = cur.copy(
            sessionReadCount = cur.sessionReadCount + readCount.toLong(),
            lastReadAtMs = clockMs(),
            lastOperation = operation.ifBlank { cur.lastOperation }
        )
    }

    @Synchronized
    fun tripQuotaPause(reason: String, operation: String = ""): FirestoreQuotaStatus {
        val now = clockMs()
        val prev = _status.value
        val nextReset = if (prev.isPaused && prev.nextRetryAfterMs > now) {
            prev.nextRetryAfterMs
        } else {
            computeNextQuotaResetEpochMs(now)
        }
        val updated = prev.copy(
            isPaused = true,
            pausedAtMs = if (prev.isPaused) prev.pausedAtMs else now,
            nextRetryAfterMs = nextReset,
            lastOperation = operation.ifBlank { prev.lastOperation },
            lastReason = reason.trim().take(240).ifBlank { "RESOURCE_EXHAUSTED: Quota limit exceeded." },
            hitCount = prev.hitCount + 1
        )
        _status.value = updated
        return updated
    }

    @Synchronized
    fun isPaused(): Boolean {
        val cur = _status.value
        if (!cur.isPaused) return false
        val now = clockMs()
        if (now >= cur.nextRetryAfterMs) {
            _status.value = cur.copy(
                isPaused = false,
                pausedAtMs = 0L,
                nextRetryAfterMs = 0L,
                lastReason = ""
            )
            return false
        }
        return true
    }

    @Synchronized
    fun currentMessage(): String =
        if (isPaused()) _status.value.userFriendlyMessage(clockMs()) else ""

    @Synchronized
    fun allowManualRetry() {
        val cur = _status.value
        _status.value = cur.copy(
            isPaused = false,
            pausedAtMs = 0L,
            nextRetryAfterMs = 0L,
            lastReason = ""
        )
    }
}

class FirestoreQuotaPausedException(
    message: String = FirestoreQuotaGuard.currentMessage()
        .ifBlank { "Cloud sync paused safely until Firestore daily quota resets." }
) : IllegalStateException(message)
