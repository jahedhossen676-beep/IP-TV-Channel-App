package com.example.data.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.example.data.model.CatalogMetrics
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.random.Random

data class FirestoreQuotaStatus(
    val isPaused: Boolean = false,
    val pausedAtMs: Long = 0L,
    val nextRetryAfterMs: Long = 0L,
    val lastOperation: String = "",
    val lastReason: String = "",
    val hitCount: Int = 0,
    val sessionReadCount: Long = 0L,
    val lastReadAtMs: Long = 0L,
    val sessionCacheHitCount: Long = 0L,
    val lastCacheHitAtMs: Long = 0L,
    val lastManualRetryAttemptMs: Long = 0L,
    val lastSyncCompletedAtMs: Long = 0L
) {
    fun nextRetryFormattedUtc(): String {
        if (nextRetryAfterMs <= 0L) return ""
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date(nextRetryAfterMs))
    }

    fun nextRetryFormattedDhaka(): String {
        if (nextRetryAfterMs <= 0L) return ""
        val fmt = SimpleDateFormat("yyyy-MM-dd hh:mm a 'BD'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("Asia/Dhaka")
        return fmt.format(Date(nextRetryAfterMs))
    }

    fun remainingDurationLabel(nowMs: Long = System.currentTimeMillis()): String {
        if (!isPaused || nextRetryAfterMs <= nowMs) return "ready to retry"
        val diffMins = ((nextRetryAfterMs - nowMs) + 59_999L) / 60_000L
        val hours = diffMins / 60L
        val mins = diffMins % 60L
        return if (hours > 0L) "${hours}h ${mins}m" else "${mins}m"
    }

    fun remainingDurationLabelBn(nowMs: Long = System.currentTimeMillis()): String {
        if (!isPaused || nextRetryAfterMs <= nowMs) return "পুনরায় চেষ্টা করা যাবে"
        val diffMins = ((nextRetryAfterMs - nowMs) + 59_999L) / 60_000L
        val hours = diffMins / 60L
        val mins = diffMins % 60L
        return if (hours > 0L) "${hours} ঘণ্টা ${mins} মিনিট" else "${mins} মিনিট"
    }

    fun manualRetryCooldownRemainingSec(
        nowMs: Long = System.currentTimeMillis(),
        cooldownMs: Long = FirestoreQuotaGuard.MANUAL_RETRY_COOLDOWN_MS
    ): Long {
        if (lastManualRetryAttemptMs <= 0L) return 0L
        val elapsed = nowMs - lastManualRetryAttemptMs
        if (elapsed >= cooldownMs) return 0L
        return ((cooldownMs - elapsed) + 999L) / 1_000L
    }

    fun bengaliStatusTitle(): String =
        if (isPaused) "ক্লাউড সিঙ্ক সাময়িকভাবে বিরতিতে (দৈনিক কোটা শেষ)"
        else "ক্লাউড সিঙ্ক সক্রিয় (অনলাইন)"

    fun bengaliSummaryMessage(nowMs: Long = System.currentTimeMillis()): String {
        if (!isPaused) {
            return "ক্লাউড সিঙ্ক সচল আছে এবং অফলাইন ক্যাশের সাথে সমন্বয় করছে।"
        }
        val bdTime = nextRetryFormattedDhaka()
        val utcTime = nextRetryFormattedUtc()
        val waitBn = remainingDurationLabelBn(nowMs)
        return "ফায়ারস্টোর ফ্রি প্ল্যানের দৈনিক রিড কোটা শেষ হয়েছে (RESOURCE_EXHAUSTED)। " +
            "তবে অফলাইন ক্যাশ ও ৩০,৩৫১+ চ্যানেলের ডাটাবেস সম্পূর্ণ সচল আছে। " +
            "নিরাপদ সিঙ্ক সময়: $bdTime ($utcTime, বাকি ~$waitBn)।"
    }

    fun userFriendlyMessage(nowMs: Long = System.currentTimeMillis()): String {
        if (!isPaused) return ""
        val wait = remainingDurationLabel(nowMs)
        val resetUtc = nextRetryFormattedUtc()
        return "Cloud sync paused safely: daily Firestore free-tier quota reached (RESOURCE_EXHAUSTED). " +
            "Offline cache & bundled catalog are active. Next safe sync window: $resetUtc (~$wait)."
    }
}

sealed class ManualRetryOutcome {
    data object AlreadyOnline : ManualRetryOutcome()
    data class CooldownActive(
        val remainingSeconds: Long,
        val beforeResetWindow: Boolean,
        val status: FirestoreQuotaStatus
    ) : ManualRetryOutcome()
    data class ProbeSucceeded(val status: FirestoreQuotaStatus) : ManualRetryOutcome()
    data class ProbeBlockedQuota(val status: FirestoreQuotaStatus) : ManualRetryOutcome()
    data class ProbeFailed(val message: String, val status: FirestoreQuotaStatus) : ManualRetryOutcome()
}

/**
 * Shared circuit-breaker protecting the app from hammering Firestore after
 * `RESOURCE_EXHAUSTED` (free-tier daily read/write limit). It never bypasses
 * quotas — instead it pauses remote calls until the daily reset window (08:00 UTC /
 * midnight Pacific Time), persists across restarts, and keeps Room SQLite & bundled
 * data operating seamlessly offline.
 */
object FirestoreQuotaGuard {

    const val MANUAL_RETRY_COOLDOWN_MS = 5L * 60L * 1000L
    const val SEED_CHECK_COOLDOWN_MS = 24L * 60L * 60L * 1000L
    private const val PREFS_NAME = "iptv_quota_guard_prefs"
    private const val KEY_IS_PAUSED = "is_paused"
    private const val KEY_PAUSED_AT_MS = "paused_at_ms"
    private const val KEY_NEXT_RETRY_AT_MS = "next_retry_at_ms"
    private const val KEY_LAST_OP = "last_operation"
    private const val KEY_LAST_REASON = "last_reason"
    private const val KEY_HIT_COUNT = "hit_count"
    private const val KEY_LAST_MANUAL_RETRY_MS = "last_manual_retry_ms"
    private const val KEY_LAST_SYNC_COMPLETED_MS = "last_sync_completed_ms"
    private const val KEY_LAST_SEED_CHECK_MS = "last_seed_check_ms"
    private const val KEY_CACHED_METRICS_JSON = "cached_metrics_json"
    private const val KEY_CACHED_METRICS_AT_MS = "cached_metrics_at_ms"

    @Volatile
    internal var clockMs: () -> Long = { System.currentTimeMillis() }

    @Volatile
    private var prefs: SharedPreferences? = null

    private val _status = MutableStateFlow(FirestoreQuotaStatus())
    val status: StateFlow<FirestoreQuotaStatus> = _status.asStateFlow()

    @Synchronized
    fun attachContext(context: Context) {
        val appCtx = context.applicationContext ?: context
        if (prefs == null) {
            prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }
        val p = prefs ?: return
        val now = clockMs()
        val persistedPaused = p.getBoolean(KEY_IS_PAUSED, false)
        val nextRetry = p.getLong(KEY_NEXT_RETRY_AT_MS, 0L)
        val stillPaused = persistedPaused && nextRetry > now
        if (persistedPaused && !stillPaused) {
            p.edit {
                putBoolean(KEY_IS_PAUSED, false)
                putLong(KEY_PAUSED_AT_MS, 0L)
                putLong(KEY_NEXT_RETRY_AT_MS, 0L)
                putString(KEY_LAST_REASON, "")
            }
        }
        val cur = _status.value
        _status.value = cur.copy(
            isPaused = if (stillPaused) true else cur.isPaused,
            pausedAtMs = if (stillPaused) p.getLong(KEY_PAUSED_AT_MS, 0L) else cur.pausedAtMs,
            nextRetryAfterMs = if (stillPaused) nextRetry else cur.nextRetryAfterMs,
            lastOperation = p.getString(KEY_LAST_OP, "").orEmpty().ifBlank { cur.lastOperation },
            lastReason = if (stillPaused) p.getString(KEY_LAST_REASON, "").orEmpty() else cur.lastReason,
            hitCount = maxOf(cur.hitCount, p.getInt(KEY_HIT_COUNT, 0)),
            lastManualRetryAttemptMs = maxOf(
                cur.lastManualRetryAttemptMs,
                p.getLong(KEY_LAST_MANUAL_RETRY_MS, 0L)
            ),
            lastSyncCompletedAtMs = maxOf(
                cur.lastSyncCompletedAtMs,
                p.getLong(KEY_LAST_SYNC_COMPLETED_MS, 0L)
            )
        )
    }

    private fun persistPauseState(status: FirestoreQuotaStatus) {
        prefs?.edit {
            putBoolean(KEY_IS_PAUSED, status.isPaused)
            putLong(KEY_PAUSED_AT_MS, status.pausedAtMs)
            putLong(KEY_NEXT_RETRY_AT_MS, status.nextRetryAfterMs)
            putString(KEY_LAST_OP, status.lastOperation)
            putString(KEY_LAST_REASON, status.lastReason)
            putInt(KEY_HIT_COUNT, status.hitCount)
            putLong(KEY_LAST_MANUAL_RETRY_MS, status.lastManualRetryAttemptMs)
            putLong(KEY_LAST_SYNC_COMPLETED_MS, status.lastSyncCompletedAtMs)
        }
    }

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
    fun recordCacheHit(source: String = "") {
        val cur = _status.value
        _status.value = cur.copy(
            sessionCacheHitCount = cur.sessionCacheHitCount + 1L,
            lastCacheHitAtMs = clockMs(),
            lastOperation = source.ifBlank { cur.lastOperation }
        )
    }

    @Synchronized
    fun markCloudSyncCompleted(nowMs: Long = clockMs()) {
        val updated = _status.value.copy(lastSyncCompletedAtMs = nowMs)
        _status.value = updated
        prefs?.edit { putLong(KEY_LAST_SYNC_COMPLETED_MS, nowMs) }
    }

    @Synchronized
    fun shouldSkipAutoSeedCheck(nowMs: Long = clockMs()): Boolean {
        val lastCheck = prefs?.getLong(KEY_LAST_SEED_CHECK_MS, 0L) ?: 0L
        return lastCheck > 0L && (nowMs - lastCheck) in 0L until SEED_CHECK_COOLDOWN_MS
    }

    @Synchronized
    fun markSeedCheckCompleted(nowMs: Long = clockMs()) {
        prefs?.edit { putLong(KEY_LAST_SEED_CHECK_MS, nowMs) }
    }

    @Synchronized
    fun savePersistedCatalogMetrics(metrics: CatalogMetrics, savedAtMs: Long = clockMs()) {
        val json = JSONObject()
            .put("totalRecords", metrics.totalRecords)
            .put("verifiedLiveStreams", metrics.verifiedLiveStreams)
            .put("unverifiedChannels", metrics.unverifiedChannels)
            .put("brokenChannels", metrics.brokenChannels)
            .put("authRequiredChannels", metrics.authRequiredChannels)
            .put("invalidUrlChannels", metrics.invalidUrlChannels)
            .put("disabledChannels", metrics.disabledChannels)
            .put("freeChannels", metrics.freeChannels)
            .put("paidChannels", metrics.paidChannels)
            .put("directoryOnlyChannels", metrics.directoryOnlyChannels)
            .put("offlineChannels", metrics.offlineChannels)
            .put("totalCountries", metrics.totalCountries)
            .put("totalCategories", metrics.totalCategories)
            .put("verifiedWorkingStrictCount", metrics.verifiedWorkingStrictCount)
            .put("metadataOnlyCount", metrics.metadataOnlyCount)
            .put("fromServerAggregation", metrics.fromServerAggregation)
            .toString()
        prefs?.edit {
            putString(KEY_CACHED_METRICS_JSON, json)
            putLong(KEY_CACHED_METRICS_AT_MS, savedAtMs)
        }
    }

    @Synchronized
    fun loadPersistedCatalogMetrics(): Pair<CatalogMetrics, Long>? {
        val p = prefs ?: return null
        val raw = p.getString(KEY_CACHED_METRICS_JSON, null) ?: return null
        val savedAt = p.getLong(KEY_CACHED_METRICS_AT_MS, 0L)
        if (savedAt <= 0L) return null
        val metrics = runCatching {
            val o = JSONObject(raw)
            CatalogMetrics(
                totalRecords = o.optLong("totalRecords", 0L),
                verifiedLiveStreams = o.optLong("verifiedLiveStreams", 0L),
                unverifiedChannels = o.optLong("unverifiedChannels", 0L),
                brokenChannels = o.optLong("brokenChannels", 0L),
                authRequiredChannels = o.optLong("authRequiredChannels", 0L),
                invalidUrlChannels = o.optLong("invalidUrlChannels", 0L),
                disabledChannels = o.optLong("disabledChannels", 0L),
                freeChannels = o.optLong("freeChannels", 0L),
                paidChannels = o.optLong("paidChannels", 0L),
                directoryOnlyChannels = o.optLong("directoryOnlyChannels", 0L),
                offlineChannels = o.optLong("offlineChannels", 0L),
                totalCountries = o.optLong("totalCountries", 0L),
                totalCategories = o.optLong("totalCategories", 0L),
                verifiedWorkingStrictCount = o.optLong("verifiedWorkingStrictCount", 0L),
                metadataOnlyCount = o.optLong("metadataOnlyCount", 0L),
                fromServerAggregation = o.optBoolean("fromServerAggregation", false)
            )
        }.getOrNull() ?: return null
        return metrics to savedAt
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
            hitCount = prev.hitCount + 1,
            lastManualRetryAttemptMs = if (!prev.isPaused) now else prev.lastManualRetryAttemptMs
        )
        _status.value = updated
        persistPauseState(updated)
        return updated
    }

    @Synchronized
    fun isPaused(): Boolean {
        val cur = _status.value
        if (!cur.isPaused) return false
        val now = clockMs()
        if (now >= cur.nextRetryAfterMs) {
            val cleared = cur.copy(
                isPaused = false,
                pausedAtMs = 0L,
                nextRetryAfterMs = 0L,
                lastReason = ""
            )
            _status.value = cleared
            persistPauseState(cleared)
            return false
        }
        return true
    }

    @Synchronized
    fun currentMessage(): String =
        if (isPaused()) _status.value.userFriendlyMessage(clockMs()) else ""

    @Synchronized
    fun currentBengaliMessage(): String =
        if (isPaused()) _status.value.bengaliSummaryMessage(clockMs()) else ""

    /**
     * Protects manual Retry from firing excessive Firestore requests before quota reset
     * or within [MANUAL_RETRY_COOLDOWN_MS]. Never attempts to bypass quota limits.
     */
    suspend fun trySafeManualRetry(
        probeSingleRead: suspend () -> Result<Unit>
    ): ManualRetryOutcome {
        if (!isPaused()) {
            return ManualRetryOutcome.AlreadyOnline
        }
        val now = clockMs()
        val snapshot = _status.value
        val cooldownSec = snapshot.manualRetryCooldownRemainingSec(now, MANUAL_RETRY_COOLDOWN_MS)
        if (cooldownSec > 0L) {
            return ManualRetryOutcome.CooldownActive(
                remainingSeconds = cooldownSec,
                beforeResetWindow = now < snapshot.nextRetryAfterMs,
                status = snapshot
            )
        }
        // Record retry attempt BEFORE performing the single 1-doc probe so rapid clicks never stack reads.
        synchronized(this) {
            val marked = _status.value.copy(lastManualRetryAttemptMs = now)
            _status.value = marked
            persistPauseState(marked)
        }
        val result = probeSingleRead()
        return if (result.isSuccess) {
            allowManualRetry()
            markCloudSyncCompleted(now)
            ManualRetryOutcome.ProbeSucceeded(_status.value)
        } else {
            val err = result.exceptionOrNull()
            if (isQuotaExceededError(err)) {
                val tripped = tripQuotaPause(
                    reason = err?.message.orEmpty(),
                    operation = "manual_retry_probe"
                )
                ManualRetryOutcome.ProbeBlockedQuota(tripped)
            } else {
                ManualRetryOutcome.ProbeFailed(
                    message = err?.localizedMessage ?: "Cloud unreachable",
                    status = _status.value
                )
            }
        }
    }

    @Synchronized
    fun allowManualRetry() {
        val cur = _status.value
        val cleared = cur.copy(
            isPaused = false,
            pausedAtMs = 0L,
            nextRetryAfterMs = 0L,
            lastReason = "",
            lastManualRetryAttemptMs = 0L
        )
        _status.value = cleared
        persistPauseState(cleared)
    }

    @Synchronized
    internal fun resetForTesting() {
        clockMs = { System.currentTimeMillis() }
        val fresh = FirestoreQuotaStatus()
        _status.value = fresh
        prefs?.edit { clear() }
    }
}

object FirestoreBackoff {

    fun isTransientError(throwable: Throwable?): Boolean {
        if (throwable == null || FirestoreQuotaGuard.isQuotaExceededError(throwable)) return false
        return generateSequence(throwable) { it.cause }
            .take(10)
            .any { t ->
                when (t) {
                    is FirebaseFirestoreException -> t.code in setOf(
                        FirebaseFirestoreException.Code.UNAVAILABLE,
                        FirebaseFirestoreException.Code.ABORTED,
                        FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
                        FirebaseFirestoreException.Code.UNKNOWN,
                        FirebaseFirestoreException.Code.INTERNAL
                    )
                    is IOException -> true
                    else -> false
                }
            }
    }

    suspend fun <T> withExponentialBackoff(
        operation: String,
        maxAttempts: Int = 3,
        initialDelayMs: Long = 800L,
        maxDelayMs: Long = 6_400L,
        block: suspend () -> T
    ): T {
        var attempt = 0
        while (true) {
            if (FirestoreQuotaGuard.isPaused()) {
                throw FirestoreQuotaPausedException()
            }
            try {
                return block()
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                if (FirestoreQuotaGuard.isQuotaExceededError(e)) {
                    FirestoreQuotaGuard.tripQuotaPause(
                        reason = e.message.orEmpty(),
                        operation = operation
                    )
                    throw e
                }
                attempt++
                if (attempt >= maxAttempts || !isTransientError(e)) {
                    throw e
                }
                val baseDelay = (initialDelayMs shl (attempt - 1).coerceAtMost(6)).coerceAtMost(maxDelayMs)
                val jitter = Random.nextLong(0L, (baseDelay / 4L).coerceAtLeast(1L))
                delay(baseDelay + jitter)
            }
        }
    }
}

class FirestoreQuotaPausedException(
    message: String = FirestoreQuotaGuard.currentMessage()
        .ifBlank { "Cloud sync paused safely until Firestore daily quota resets." }
) : IllegalStateException(message)
