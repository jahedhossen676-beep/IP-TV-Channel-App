package com.example.data.repository

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class DailyOtpQuotaStatus(
    val dayKey: String,
    val usedCount: Int,
    val limit: Int = SessionAndQuotaPolicy.DAILY_PHONE_OTP_LIMIT
) {
    val remainingCount: Int get() = (limit - usedCount).coerceAtLeast(0)
    val isLimitReached: Boolean get() = usedCount >= limit
}

/**
 * Centralized rules for:
 *  - 15-day signed-in session expiry (auto sign-out and prompt re-login after 15 days).
 *  - Daily 30-request Phone OTP safety cap (redirects users politely to free Gmail/Google login).
 *
 * Note: The daily Phone OTP counter is stored locally on-device in DataStore to prevent
 * repeated/accidental SMS requests without enabling paid server billing. To enforce a global
 * cross-device cap, also configure SMS quota limits in Google Cloud / Firebase Console.
 */
object SessionAndQuotaPolicy {
    const val SESSION_MAX_AGE_DAYS = 15L
    const val SESSION_MAX_AGE_MS = SESSION_MAX_AGE_DAYS * 24L * 60L * 60L * 1_000L
    const val DAILY_PHONE_OTP_LIMIT = 30

    fun currentDayKey(nowMs: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("Asia/Dhaka")
        return fmt.format(Date(nowMs))
    }

    fun isSessionExpired(
        signedInAtMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (signedInAtMs <= 0L || nowMs <= signedInAtMs) return false
        return (nowMs - signedInAtMs) >= SESSION_MAX_AGE_MS
    }

    fun remainingSessionDays(
        signedInAtMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): Int {
        if (signedInAtMs <= 0L) return SESSION_MAX_AGE_DAYS.toInt()
        val elapsed = (nowMs - signedInAtMs).coerceAtLeast(0L)
        val remainingMs = (SESSION_MAX_AGE_MS - elapsed).coerceAtLeast(0L)
        val dayMs = 24L * 60L * 60L * 1_000L
        return ((remainingMs + dayMs - 1L) / dayMs).toInt().coerceIn(0, SESSION_MAX_AGE_DAYS.toInt())
    }

    fun evaluateDailyOtpQuota(
        storedDayKey: String,
        storedCount: Int,
        todayKey: String = currentDayKey(),
        limit: Int = DAILY_PHONE_OTP_LIMIT
    ): DailyOtpQuotaStatus {
        val normalizedCount = if (storedDayKey == todayKey) storedCount.coerceAtLeast(0) else 0
        return DailyOtpQuotaStatus(
            dayKey = todayKey,
            usedCount = normalizedCount,
            limit = limit
        )
    }

    fun sessionExpiredUserMessage(): String =
        "আপনার ১৫ দিনের লগইন মেয়াদ শেষ হয়েছে। চালিয়ে যেতে আবার লগইন করুন (Gmail দিয়ে বিনামূল্যে)।"

    fun dailyOtpLimitReachedMessage(limit: Int = DAILY_PHONE_OTP_LIMIT): String =
        "আজকের $limit জন কাস্টমারের Phone OTP লগইন সীমা শেষ হয়েছে। কোনো সমস্যা নেই—দয়া করে নিচের Gmail (Google) বা Email বাটন ব্যবহার করে বিনামূল্যে লগইন করুন।"
}
