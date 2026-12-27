package com.example

import com.example.ui.screens.auth.AuthErrorMapper
import com.example.ui.screens.auth.AuthFormValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthFormValidatorUnitTest {

    @Test
    fun emailValidation_acceptsValidAndRejectsInvalidEmails() {
        assertTrue(AuthFormValidator.isValidEmail("viewer@gmail.com"))
        assertTrue(AuthFormValidator.isValidEmail("jahed.hossen+tv@example.org"))
        assertFalse(AuthFormValidator.isValidEmail(""))
        assertFalse(AuthFormValidator.isValidEmail("not-an-email"))
        assertFalse(AuthFormValidator.isValidEmail("user@domain"))
        assertFalse(AuthFormValidator.isValidEmail("bad..dots@gmail.com"))
    }

    @Test
    fun signInValidation_checksEmailAndPasswordRules() {
        val empty = AuthFormValidator.validateSignIn("", "")
        assertFalse(empty.isValid)
        assertNotNull(empty.emailError)
        assertNotNull(empty.passwordError)

        val shortPass = AuthFormValidator.validateSignIn("viewer@example.com", "123")
        assertFalse(shortPass.isValid)
        assertNull(shortPass.emailError)
        assertNotNull(shortPass.passwordError)

        val valid = AuthFormValidator.validateSignIn("viewer@example.com", "Secret123")
        assertTrue(valid.isValid)
        assertNull(valid.emailError)
        assertNull(valid.passwordError)
    }

    @Test
    fun signUpValidation_enforcesNameEmailPasswordAndConfirmation() {
        val invalid = AuthFormValidator.validateSignUp(
            fullName = "A",
            email = "wrong",
            password = "123",
            confirmPassword = "456"
        )
        assertFalse(invalid.isValid)
        assertNotNull(invalid.fullNameError)
        assertNotNull(invalid.emailError)
        assertNotNull(invalid.passwordError)
        assertNotNull(invalid.confirmPasswordError)

        val mismatch = AuthFormValidator.validateSignUp(
            fullName = "Jahed Hossen",
            email = "jahed@example.com",
            password = "Password1!",
            confirmPassword = "Password2!"
        )
        assertFalse(mismatch.isValid)
        assertNull(mismatch.fullNameError)
        assertNull(mismatch.emailError)
        assertNull(mismatch.passwordError)
        assertEquals("Passwords do not match.", mismatch.confirmPasswordError)

        val valid = AuthFormValidator.validateSignUp(
            fullName = "Jahed Hossen",
            email = "jahed@example.com",
            password = "Password1!",
            confirmPassword = "Password1!"
        )
        assertTrue(valid.isValid)
    }

    @Test
    fun passwordStrengthLabel_classifiesWeakFairStrong() {
        assertEquals("", AuthFormValidator.passwordStrengthLabel(""))
        assertEquals("Weak", AuthFormValidator.passwordStrengthLabel("1234"))
        assertEquals("Weak", AuthFormValidator.passwordStrengthLabel("abcdef"))
        assertEquals("Fair", AuthFormValidator.passwordStrengthLabel("Abcdefgh"))
        assertEquals("Strong", AuthFormValidator.passwordStrengthLabel("Abc123!@"))
    }

    @Test
    fun gmailDetection_matchesGmailAndGooglemailOnly() {
        assertTrue(AuthFormValidator.isGmailAddress("user@gmail.com"))
        assertTrue(AuthFormValidator.isGmailAddress("USER@GOOGLEMAIL.COM"))
        assertFalse(AuthFormValidator.isGmailAddress("user@yahoo.com"))
        assertFalse(AuthFormValidator.isGmailAddress("user@gmail.fake.com"))
    }

    @Test
    fun accountTypeAndProviderLabels_reflectProviderAndAdminStatus() {
        assertEquals("Google OAuth", AuthFormValidator.resolveProviderBadgeLabel(listOf("google.com")))
        assertEquals("Email & Password", AuthFormValidator.resolveProviderBadgeLabel(listOf("password")))
        assertEquals("Google Account", AuthFormValidator.resolveAccountTypeLabel(listOf("google.com"), isAdmin = false))
        assertEquals(
            "Google Account • Administrator",
            AuthFormValidator.resolveAccountTypeLabel(listOf("google.com"), isAdmin = true)
        )
        assertEquals(
            "Email & Password Account",
            AuthFormValidator.resolveAccountTypeLabel(listOf("password"), isAdmin = false)
        )
    }

    @Test
    fun errorMapper_returnsFriendlyMessagesWithoutExposingSecrets() {
        assertTrue(
            AuthErrorMapper.mapErrorMessage("ERROR_EMAIL_ALREADY_IN_USE", null)
                .contains("already exists", ignoreCase = true)
        )
        assertTrue(
            AuthErrorMapper.mapErrorMessage("ERROR_WRONG_PASSWORD", null)
                .contains("Incorrect email or password", ignoreCase = true)
        )
        assertTrue(
            AuthErrorMapper.mapErrorMessage("ERROR_NETWORK_REQUEST_FAILED", null)
                .contains("Network error", ignoreCase = true)
        )
        assertTrue(
            AuthErrorMapper.mapErrorMessage("ERROR_OPERATION_NOT_ALLOWED", null)
                .contains("Firebase Console", ignoreCase = true)
        )
        assertTrue(
            AuthErrorMapper.mapErrorMessage("ERROR_TOO_MANY_REQUESTS", null)
                .contains("Too many attempts", ignoreCase = true)
        )
        assertTrue(
            AuthErrorMapper.mapErrorMessage(null, "java.net.UnknownHostException: network unreachable")
                .contains("Network error", ignoreCase = true)
        )
    }
}
