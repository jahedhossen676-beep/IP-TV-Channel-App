package com.example.ui.screens.auth

enum class AuthMode {
    WELCOME,
    EMAIL_SIGN_IN,
    CREATE_ACCOUNT
}

data class PhoneCountryCode(
    val dialCode: String,
    val countryName: String,
    val isoCode: String
)

data class PhoneNormalizationResult(
    val e164: String? = null,
    val error: String? = null
) {
    val isValid: Boolean get() = e164 != null && error == null
}

data class SignInValidationResult(
    val emailError: String? = null,
    val passwordError: String? = null
) {
    val isValid: Boolean get() = emailError == null && passwordError == null
}

data class SignUpValidationResult(
    val fullNameError: String? = null,
    val emailError: String? = null,
    val passwordError: String? = null,
    val confirmPasswordError: String? = null
) {
    val isValid: Boolean
        get() = fullNameError == null &&
            emailError == null &&
            passwordError == null &&
            confirmPasswordError == null
}

object AuthFormValidator {

    private val EMAIL_REGEX = Regex("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$")
    const val MIN_PASSWORD_LENGTH = 6
    const val MAX_NAME_LENGTH = 80
    const val MAX_EMAIL_LENGTH = 160

    fun isValidEmail(email: String): Boolean {
        val trimmed = email.trim()
        return trimmed.isNotEmpty() &&
            trimmed.length <= MAX_EMAIL_LENGTH &&
            !trimmed.contains("..") &&
            EMAIL_REGEX.matches(trimmed)
    }

    fun validateEmailHint(email: String): String? {
        val trimmed = email.trim()
        return when {
            trimmed.isEmpty() -> "Please enter your email address."
            trimmed.length > MAX_EMAIL_LENGTH -> "Email address is too long."
            !isValidEmail(trimmed) -> "Please enter a valid email address."
            else -> null
        }
    }

    fun validateSignIn(email: String, password: String): SignInValidationResult {
        val emailErr = validateEmailHint(email)
        val passErr = when {
            password.isEmpty() -> "Please enter your password."
            password.length < MIN_PASSWORD_LENGTH ->
                "Password must be at least $MIN_PASSWORD_LENGTH characters."
            else -> null
        }
        return SignInValidationResult(emailError = emailErr, passwordError = passErr)
    }

    fun validateSignUp(
        fullName: String,
        email: String,
        password: String,
        confirmPassword: String
    ): SignUpValidationResult {
        val cleanName = fullName.trim()
        val nameErr = when {
            cleanName.isEmpty() -> "Please enter your full name."
            cleanName.length < 2 -> "Full name must be at least 2 characters."
            cleanName.length > MAX_NAME_LENGTH -> "Full name cannot exceed $MAX_NAME_LENGTH characters."
            else -> null
        }
        val emailErr = validateEmailHint(email)
        val passErr = when {
            password.isEmpty() -> "Please create a password."
            password.length < MIN_PASSWORD_LENGTH ->
                "Password must be at least $MIN_PASSWORD_LENGTH characters."
            else -> null
        }
        val confirmErr = when {
            confirmPassword.isEmpty() -> "Please confirm your password."
            confirmPassword != password -> "Passwords do not match."
            else -> null
        }
        return SignUpValidationResult(
            fullNameError = nameErr,
            emailError = emailErr,
            passwordError = passErr,
            confirmPasswordError = confirmErr
        )
    }

    fun passwordStrengthLabel(password: String): String {
        if (password.isEmpty()) return ""
        val hasUpper = password.any { it.isUpperCase() }
        val hasDigit = password.any { it.isDigit() }
        val hasSymbol = password.any { !it.isLetterOrDigit() }
        val score = listOf(
            password.length >= 8,
            hasUpper,
            hasDigit,
            hasSymbol
        ).count { it }
        return when {
            password.length < MIN_PASSWORD_LENGTH -> "Weak"
            score >= 3 -> "Strong"
            score >= 2 -> "Fair"
            else -> "Weak"
        }
    }

    fun resolveProviderBadgeLabel(providerIds: List<String>): String {
        return when {
            providerIds.contains("google.com") -> "Google OAuth"
            providerIds.contains("phone") -> "Phone (OTP)"
            providerIds.contains("password") -> "Email & Password"
            providerIds.isEmpty() -> "Firebase Auth"
            else -> providerIds.first().replaceFirstChar { it.uppercase() }
        }
    }

    fun resolveAccountTypeLabel(providerIds: List<String>, isAdmin: Boolean): String {
        val baseType = when {
            providerIds.contains("google.com") -> "Google Account"
            providerIds.contains("phone") -> "Phone OTP Account"
            providerIds.contains("password") -> "Email & Password Account"
            else -> "Verified Member"
        }
        return if (isAdmin) "$baseType • Administrator" else baseType
    }

    fun isGmailAddress(email: String): Boolean {
        val lower = email.trim().lowercase()
        return lower.endsWith("@gmail.com") || lower.endsWith("@googlemail.com")
    }

    val SUPPORTED_COUNTRY_CODES: List<PhoneCountryCode> = listOf(
        PhoneCountryCode("+880", "Bangladesh", "BD"),
        PhoneCountryCode("+91", "India", "IN"),
        PhoneCountryCode("+92", "Pakistan", "PK"),
        PhoneCountryCode("+1", "USA / Canada", "US"),
        PhoneCountryCode("+44", "United Kingdom", "GB"),
        PhoneCountryCode("+971", "UAE", "AE"),
        PhoneCountryCode("+966", "Saudi Arabia", "SA"),
        PhoneCountryCode("+60", "Malaysia", "MY")
    )

    const val OTP_CODE_LENGTH = 6

    fun normalizePhoneToE164(countryDialCode: String, rawLocalNumber: String): PhoneNormalizationResult {
        val cleanDial = countryDialCode.trim().let { if (it.startsWith("+")) it else "+$it" }
        val dialDigits = cleanDial.drop(1).filter { it.isDigit() }
        if (dialDigits.isEmpty() || dialDigits.length > 4) {
            return PhoneNormalizationResult(error = "Invalid country code.")
        }
        val trimmed = rawLocalNumber.trim()
        if (trimmed.isEmpty()) {
            return PhoneNormalizationResult(error = "Please enter your mobile number.")
        }
        if (trimmed.startsWith("+")) {
            val allDigits = trimmed.drop(1).filter { it.isDigit() }
            return if (allDigits.length in 8..15) {
                PhoneNormalizationResult(e164 = "+$allDigits")
            } else {
                PhoneNormalizationResult(error = "Enter a valid phone number with country code.")
            }
        }
        if (trimmed.any { !it.isDigit() && it != ' ' && it != '-' && it != '(' && it != ')' }) {
            return PhoneNormalizationResult(error = "Phone number should contain only digits.")
        }
        val stripped = trimmed.filter { it.isDigit() }
        // Strip leading trunk '0' or international '00' prefix
        var subscriberDigits = stripped.trimStart('0')
        // If user entered country code digits without '+', e.g. 8801712345678 under +880 or 12025550123 under +1,
        // strip the duplicate country code while preserving valid 10-digit local numbers that happen to start with dialDigits.
        val hasDuplicateDialCode = when {
            dialDigits == "1" -> subscriberDigits.length == 11 && subscriberDigits.startsWith("1")
            dialDigits.length >= 2 -> {
                subscriberDigits.startsWith(dialDigits) &&
                    (dialDigits.length + subscriberDigits.length) > 12 &&
                    (subscriberDigits.length - dialDigits.length) in 7..12
            }
            else -> false
        }
        if (hasDuplicateDialCode) {
            subscriberDigits = subscriberDigits.drop(dialDigits.length).trimStart('0')
        }
        val fullDigits = dialDigits + subscriberDigits
        if (subscriberDigits.length < 6 || fullDigits.length !in 9..15) {
            return PhoneNormalizationResult(error = "Please enter a valid mobile number for $cleanDial.")
        }
        return PhoneNormalizationResult(e164 = "+$fullDigits")
    }

    fun validateOtpCode(code: String): String? {
        val trimmed = code.trim()
        return when {
            trimmed.isEmpty() -> "Please enter the 6-digit OTP code."
            !trimmed.all { it.isDigit() } -> "OTP code must contain only digits."
            trimmed.length != OTP_CODE_LENGTH -> "OTP code must be exactly $OTP_CODE_LENGTH digits."
            else -> null
        }
    }
}

object AuthErrorMapper {

    fun mapErrorMessage(errorCode: String?, rawMessage: String?): String {
        val code = errorCode.orEmpty().uppercase()
        val msg = rawMessage.orEmpty()
        return when {
            code == "ERROR_EMAIL_ALREADY_IN_USE" || msg.contains("already in use", ignoreCase = true) ->
                "An account already exists with this email address. Please sign in instead."
            code == "ERROR_INVALID_CREDENTIAL" ||
                code == "ERROR_WRONG_PASSWORD" ||
                code == "ERROR_INVALID_LOGIN_CREDENTIALS" ->
                "Incorrect email or password. Please check your details and try again."
            code == "ERROR_USER_NOT_FOUND" ->
                "No account found for this email address."
            code == "ERROR_USER_DISABLED" ->
                "This account has been disabled. Please contact the administrator."
            msg.contains("region", ignoreCase = true) &&
                (msg.contains("sms", ignoreCase = true) || msg.contains("phone", ignoreCase = true)) ->
                "SMS OTP is blocked for this country/region in Firebase Console (Authentication → Settings → SMS Region Policy / Blaze billing). Use Google Sign-In or add a Firebase Test Phone Number."
            msg.contains("billing", ignoreCase = true) && msg.contains("sms", ignoreCase = true) ->
                "Real SMS OTP requires an active Firebase Blaze billing plan. Use free Google Sign-In or a Firebase Test Phone Number."
            code == "ERROR_OPERATION_NOT_ALLOWED" ->
                if (msg.contains("sms", ignoreCase = true) || msg.contains("phone", ignoreCase = true) || msg.contains("region", ignoreCase = true)) {
                    "Phone OTP is not enabled or SMS region is restricted in Firebase Console. Enable Authentication → Sign-in method → Phone (or use Google Sign-In)."
                } else {
                    "This sign-in method is not enabled in Firebase Console yet. Please enable it in Authentication → Sign-in method or use Continue with Google."
                }
            code == "ERROR_CAPTCHA_CHECK_FAILED" ||
                code == "ERROR_MISSING_RECAPTCHA_TOKEN" ||
                code == "ERROR_INVALID_RECAPTCHA_TOKEN" ||
                msg.contains("recaptcha", ignoreCase = true) ||
                msg.contains("safety", ignoreCase = true) ||
                msg.contains("play integrity", ignoreCase = true) ->
                "Phone security verification (reCAPTCHA / Play Integrity) failed. Make sure Chrome & Google Play Services are enabled, and add both SHA-1 & SHA-256 in Firebase Console."
            msg.contains("app check", ignoreCase = true) || code.contains("APP_CHECK") ->
                "Firebase App Check rejected this request. Register this device debug token or disable Auth App Check enforcement in Firebase Console."
            code == "ERROR_NETWORK_REQUEST_FAILED" ||
                msg.contains("network", ignoreCase = true) ||
                msg.contains("unreachable", ignoreCase = true) ||
                msg.contains("timeout", ignoreCase = true) ||
                msg.contains("timed out", ignoreCase = true) ->
                "Network error. Please check your internet connection and try again."
            code == "ERROR_WEB_CONTEXT_ALREADY_PRESENTED" ->
                "A Google Sign-In screen is already open. Please finish or close it and try again."
            code == "ERROR_WEB_STORAGE_UNSUPPORTED" ->
                "Browser storage is unavailable. Please use the main Continue with Google button."
            code == "ERROR_INVALID_VERIFICATION_CODE" || msg.contains("verification code", ignoreCase = true) ->
                "Incorrect OTP code. Please check the SMS code (or Firebase Test Number code) and try again."
            code == "ERROR_SESSION_EXPIRED" || msg.contains("sms code has expired", ignoreCase = true) ->
                "This OTP code has expired. Please tap Resend OTP to get a new code."
            code == "ERROR_INVALID_PHONE_NUMBER" ->
                "Invalid phone number format. Include your country code (for example +8801XXXXXXXXX)."
            code == "ERROR_QUOTA_EXCEEDED" ->
                "SMS OTP quota reached for today in Firebase. Please try again later or sign in free with Google."
            code == "ERROR_MISSING_CLIENT_IDENTIFIER" || code == "ERROR_APP_NOT_AUTHORIZED" ->
                "App signature (SHA-1 / SHA-256) is not authorized in Firebase Console for Phone Auth. Add both SHA-1 and SHA-256 in Firebase Project Settings."
            code == "ERROR_TOO_MANY_REQUESTS" ->
                "Too many attempts from this device/number. Please wait a few minutes and try again, or sign in with Google."
            else -> msg.takeIf { it.isNotBlank() && it.length <= 220 }
                ?: "Authentication failed. Please try again."
        }
    }
}
