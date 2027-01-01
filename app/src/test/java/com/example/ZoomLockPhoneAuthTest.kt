package com.example

import com.example.security.AppLockManager
import com.example.security.AppLockMethod
import com.example.security.AppLockSettings
import com.example.ui.screens.auth.AuthErrorMapper
import com.example.ui.screens.auth.AuthFormValidator
import com.example.ui.screens.player.PlayerZoomHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoomLockPhoneAuthTest {

    // --- Live TV Zoom & Pan Math ---

    @Test
    fun zoomScale_clampsWithinOneToFour() {
        assertEquals(1f, PlayerZoomHelper.clampScale(0.4f), 0.001f)
        assertEquals(1f, PlayerZoomHelper.clampScale(1f), 0.001f)
        assertEquals(2.5f, PlayerZoomHelper.clampScale(2.5f), 0.001f)
        assertEquals(4f, PlayerZoomHelper.clampScale(7.2f), 0.001f)
    }

    @Test
    fun zoomOffset_isZeroWhenUnzoomed_andBoundedWhenZoomed() {
        val (ux, uy) = PlayerZoomHelper.clampOffset(120f, -80f, 1f, 1080f, 608f)
        assertEquals(0f, ux, 0.001f)
        assertEquals(0f, uy, 0.001f)

        // At 2x zoom on a 1000x500 frame, max pan is +/-500 horizontally and +/-250 vertically
        val (zx, zy) = PlayerZoomHelper.clampOffset(999f, -999f, 2f, 1000f, 500f)
        assertEquals(500f, zx, 0.001f)
        assertEquals(-250f, zy, 0.001f)
    }

    @Test
    fun zoomDoubleTapAndFormatting_workAsExpected() {
        assertEquals(2f, PlayerZoomHelper.nextDoubleTapScale(1f), 0.001f)
        assertEquals(1f, PlayerZoomHelper.nextDoubleTapScale(2f), 0.001f)
        assertEquals("2.0x", PlayerZoomHelper.formatZoomLabel(2f))
        assertEquals("1.5x", PlayerZoomHelper.formatZoomLabel(1.5f))
    }

    // --- App Lock Hashing & Validation ---

    @Test
    fun appLockPin_validatesAndHashesWithUniqueSalts() {
        assertNull(AppLockManager.validatePin("1234"))
        assertNull(AppLockManager.validatePin("908172"))
        assertNotNull(AppLockManager.validatePin("12"))
        assertNotNull(AppLockManager.validatePin("1234567"))
        assertNotNull(AppLockManager.validatePin("12ab"))

        val hash1 = AppLockManager.hashPin("4829")
        val hash2 = AppLockManager.hashPin("4829")
        assertNotEquals("Each hash must use a fresh random salt", hash1, hash2)
        assertFalse("Plaintext PIN must never appear in stored record", hash1.contains("4829"))
        assertTrue(AppLockManager.verifyPin("4829", hash1))
        assertTrue(AppLockManager.verifyPin("4829", hash2))
        assertFalse(AppLockManager.verifyPin("4820", hash1))
        assertFalse(AppLockManager.verifyPin("4829", "malformed_hash"))
    }

    @Test
    fun appLockPattern_validatesAndVerifiesConstantTime() {
        assertNull(AppLockManager.validatePattern(listOf(0, 1, 2, 5)))
        assertNotNull(AppLockManager.validatePattern(listOf(0, 1, 2)))
        assertNotNull(AppLockManager.validatePattern(listOf(0, 1, 1, 2)))
        assertNotNull(AppLockManager.validatePattern(listOf(0, 1, 9, 2)))

        val hash = AppLockManager.hashPattern(listOf(0, 3, 6, 7, 8))
        assertTrue(AppLockManager.verifyPattern(listOf(0, 3, 6, 7, 8), hash))
        assertFalse(AppLockManager.verifyPattern(listOf(0, 3, 6, 7), hash))
        assertFalse(AppLockManager.verifyPattern(listOf(8, 7, 6, 3, 0), hash))
    }

    @Test
    fun appLockSettings_isEffectivelyActiveReflectsCredentialState() {
        val emptyPin = AppLockSettings(enabled = true, method = AppLockMethod.PIN, pinHash = "")
        assertFalse(emptyPin.isEffectivelyActive)

        val validPin = AppLockSettings(
            enabled = true,
            method = AppLockMethod.PIN,
            pinHash = AppLockManager.hashPin("2468")
        )
        assertTrue(validPin.isEffectivelyActive)

        val bioOnly = AppLockSettings(
            enabled = true,
            method = AppLockMethod.BIOMETRIC,
            biometricEnabled = true
        )
        assertTrue(bioOnly.isEffectivelyActive)
    }

    // --- Phone Number OTP Normalization & Validation ---

    @Test
    fun phoneNormalization_handlesBangladeshIndiaAndInternationalNumbers() {
        val bdWithZero = AuthFormValidator.normalizePhoneToE164("+880", "01712345678")
        assertTrue(bdWithZero.isValid)
        assertEquals("+8801712345678", bdWithZero.e164)

        val bdWithoutZero = AuthFormValidator.normalizePhoneToE164("+880", "1712 345 678")
        assertTrue(bdWithoutZero.isValid)
        assertEquals("+8801712345678", bdWithoutZero.e164)

        val india = AuthFormValidator.normalizePhoneToE164("+91", "9876543210")
        assertTrue(india.isValid)
        assertEquals("+919876543210", india.e164)

        val fullIntl = AuthFormValidator.normalizePhoneToE164("+880", "+447911123456")
        assertTrue(fullIntl.isValid)
        assertEquals("+447911123456", fullIntl.e164)

        val bdDuplicateDial = AuthFormValidator.normalizePhoneToE164("+880", "8801712345678")
        assertTrue(bdDuplicateDial.isValid)
        assertEquals("+8801712345678", bdDuplicateDial.e164)

        val bdZeroZeroDial = AuthFormValidator.normalizePhoneToE164("+880", "008801712345678")
        assertTrue(bdZeroZeroDial.isValid)
        assertEquals("+8801712345678", bdZeroZeroDial.e164)

        val indiaLocal91Start = AuthFormValidator.normalizePhoneToE164("+91", "9123456789")
        assertTrue(indiaLocal91Start.isValid)
        assertEquals("+919123456789", indiaLocal91Start.e164)

        val indiaDuplicateDial = AuthFormValidator.normalizePhoneToE164("+91", "919876543210")
        assertTrue(indiaDuplicateDial.isValid)
        assertEquals("+919876543210", indiaDuplicateDial.e164)

        val usDuplicateOne = AuthFormValidator.normalizePhoneToE164("+1", "12025550123")
        assertTrue(usDuplicateOne.isValid)
        assertEquals("+12025550123", usDuplicateOne.e164)

        val invalidShort = AuthFormValidator.normalizePhoneToE164("+880", "123")
        assertFalse(invalidShort.isValid)

        val invalidChars = AuthFormValidator.normalizePhoneToE164("+880", "01712abc678")
        assertFalse(invalidChars.isValid)
    }

    @Test
    fun otpValidation_andErrorMapping_workCorrectly() {
        assertNull(AuthFormValidator.validateOtpCode("123456"))
        assertNotNull(AuthFormValidator.validateOtpCode(""))
        assertNotNull(AuthFormValidator.validateOtpCode("12345"))
        assertNotNull(AuthFormValidator.validateOtpCode("12345a"))

        assertEquals("Phone (OTP)", AuthFormValidator.resolveProviderBadgeLabel(listOf("phone")))
        assertTrue(
            AuthErrorMapper.mapErrorMessage("ERROR_INVALID_VERIFICATION_CODE", null)
                .contains("OTP", ignoreCase = true)
        )
        assertTrue(
            AuthErrorMapper.mapErrorMessage("ERROR_SESSION_EXPIRED", null)
                .contains("expired", ignoreCase = true)
        )
        assertTrue(
            AuthErrorMapper.mapErrorMessage("ERROR_INVALID_LOGIN_CREDENTIALS", null)
                .contains("Incorrect email or password", ignoreCase = true)
        )
        assertTrue(
            AuthErrorMapper.mapErrorMessage("ERROR_CAPTCHA_CHECK_FAILED", null)
                .contains("reCAPTCHA", ignoreCase = true)
        )
        assertTrue(
            AuthErrorMapper.mapErrorMessage(null, "SMS unable to be sent until this region enabled")
                .contains("SMS Region Policy", ignoreCase = true)
        )
    }
}
