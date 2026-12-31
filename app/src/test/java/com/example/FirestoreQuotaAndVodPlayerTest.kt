package com.example

import com.example.data.repository.FirestoreQuotaGuard
import com.example.data.repository.IptvRepository
import com.example.data.seed.CatalogSeeder
import com.example.data.seed.WorldCountriesCatalog
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FirestoreQuotaAndVodPlayerTest {

    @After
    fun tearDown() {
        FirestoreQuotaGuard.clockMs = { System.currentTimeMillis() }
        FirestoreQuotaGuard.allowManualRetry()
    }

    @Test
    fun quotaGuard_detectsResourceExhaustedAndPausesUntilNextUtcReset() {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(2026, Calendar.DECEMBER, 25, 6, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val fixedNow = cal.timeInMillis
        FirestoreQuotaGuard.clockMs = { fixedNow }

        val nestedErr = RuntimeException(
            "wrapper",
            IllegalStateException("RESOURCE_EXHAUSTED: Quota limit exceeded. Free daily read units per project.")
        )
        assertTrue(FirestoreQuotaGuard.isQuotaExceededError(nestedErr))
        assertFalse(FirestoreQuotaGuard.isQuotaExceededError(IllegalArgumentException("bad input")))

        val status = FirestoreQuotaGuard.tripQuotaPause(nestedErr.cause!!.message!!, "list:channels")
        assertTrue(status.isPaused)
        assertTrue(FirestoreQuotaGuard.isPaused())
        assertTrue(status.userFriendlyMessage(fixedNow).contains("RESOURCE_EXHAUSTED"))
        assertTrue(status.userFriendlyMessage(fixedNow).contains("2026-12-25 08:00 UTC"))
        assertEquals("2h 0m", status.remainingDurationLabel(fixedNow))

        // Advance clock past reset boundary -> automatically unpauses
        FirestoreQuotaGuard.clockMs = { status.nextRetryAfterMs + 1_000L }
        assertFalse(FirestoreQuotaGuard.isPaused())
    }

    @Test
    fun quotaGuard_afterEightUtc_schedulesNextDayReset() {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(2026, Calendar.DECEMBER, 25, 14, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val next = FirestoreQuotaGuard.computeNextQuotaResetEpochMs(cal.timeInMillis)
        val nextCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = next }
        assertEquals(26, nextCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(8, nextCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, nextCal.get(Calendar.MINUTE))
    }

    @Test
    fun repositoryDefaultRealtimeWindow_isBoundedForFreeTierQuota() {
        assertTrue(
            "DEFAULT_REALTIME_WINDOW must stay <= 300 to avoid burning free-tier daily reads",
            IptvRepository.DEFAULT_REALTIME_WINDOW <= 300L
        )
    }

    @Test
    fun worldCountriesAndDefaultCategories_areConsistentWithNoDuplicateCodes() {
        assertTrue(WorldCountriesCatalog.allCountries.size >= 199)
        assertEquals(
            WorldCountriesCatalog.allCountries.size,
            WorldCountriesCatalog.allCountries.map { it.code.uppercase() }.toSet().size
        )
        assertEquals(22, CatalogSeeder.defaultCategories.size)
    }
}
