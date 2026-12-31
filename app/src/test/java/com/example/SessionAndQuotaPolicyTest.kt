package com.example

import com.example.data.repository.SessionAndQuotaPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionAndQuotaPolicyTest {

    @Test
    fun sessionExpiry_staysValidUntilDay15_thenExpires() {
        val base = 1_767_000_000_000L
        val oneDayMs = 24L * 60L * 60L * 1_000L

        assertFalse(SessionAndQuotaPolicy.isSessionExpired(0L, base))
        assertFalse(SessionAndQuotaPolicy.isSessionExpired(base, base + 14L * oneDayMs))
        assertEquals(1, SessionAndQuotaPolicy.remainingSessionDays(base, base + 14L * oneDayMs))

        assertTrue(SessionAndQuotaPolicy.isSessionExpired(base, base + 15L * oneDayMs))
        assertEquals(0, SessionAndQuotaPolicy.remainingSessionDays(base, base + 15L * oneDayMs))
        assertTrue(SessionAndQuotaPolicy.sessionExpiredUserMessage().contains("১৫ দিন"))
    }

    @Test
    fun dailyOtpQuota_capsAt30PerDay_andResetsNextDay() {
        val today = "2026-12-30"
        val tomorrow = "2026-12-31"

        val below = SessionAndQuotaPolicy.evaluateDailyOtpQuota(today, 29, today)
        assertFalse(below.isLimitReached)
        assertEquals(1, below.remainingCount)

        val capped = SessionAndQuotaPolicy.evaluateDailyOtpQuota(today, 30, today)
        assertTrue(capped.isLimitReached)
        assertEquals(0, capped.remainingCount)
        assertTrue(SessionAndQuotaPolicy.dailyOtpLimitReachedMessage().contains("Gmail"))

        val reset = SessionAndQuotaPolicy.evaluateDailyOtpQuota(today, 30, tomorrow)
        assertFalse(reset.isLimitReached)
        assertEquals(30, reset.remainingCount)
    }
}
