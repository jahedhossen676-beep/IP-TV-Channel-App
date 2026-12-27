package com.example.ui.screens.auth

enum class AuthMode {
    WELCOME,
    EMAIL_SIGN_IN,
    CREATE_ACCOUNT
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
            providerIds.contains("password") -> "Email & Password"
            providerIds.isEmpty() -> "Firebase Auth"
            else -> providerIds.first().replaceFirstChar { it.uppercase() }
        }
    }

    fun resolveAccountTypeLabel(providerIds: List<String>, isAdmin: Boolean): String {
        val baseType = when {
            providerIds.contains("google.com") -> "Google Account"
            providerIds.contains("password") -> "Email & Password Account"
            else -> "Verified Member"
        }
        return if (isAdmin) "$baseType • Administrator" else baseType
    }

    fun isGmailAddress(email: String): Boolean {
        val lower = email.trim().lowercase()
        return lower.endsWith("@gmail.com") || lower.endsWith("@googlemail.com")
    }
}

object AuthErrorMapper {

    fun mapErrorMessage(errorCode: String?, rawMessage: String?): String {
        val code = errorCode.orEmpty().uppercase()
        val msg = rawMessage.orEmpty()
        return when {
            code == "ERROR_EMAIL_ALREADY_IN_USE" || msg.contains("already in use", ignoreCase = true) ->
                "An account already exists with this email address. Please sign in instead."
            code == "ERROR_INVALID_CREDENTIAL" || code == "ERROR_WRONG_PASSWORD" ->
                "Incorrect email or password. Please check your details and try again."
            code == "ERROR_USER_NOT_FOUND" ->
                "No account found for this email address."
            code == "ERROR_USER_DISABLED" ->
                "This account has been disabled. Please contact the administrator."
            code == "ERROR_OPERATION_NOT_ALLOWED" ->
                "Email/Password sign-in is not yet enabled in Firebase Console. Please use Continue with Google."
            code == "ERROR_NETWORK_REQUEST_FAILED" ||
                msg.contains("network", ignoreCase = true) ||
                msg.contains("unreachable", ignoreCase = true) ||
                msg.contains("timeout", ignoreCase = true) ->
                "Network error. Please check your internet connection and try again."
            code == "ERROR_WEB_CONTEXT_ALREADY_PRESENTED" ->
                "A Google Sign-In screen is already open. Please finish or close it and try again."
            code == "ERROR_WEB_STORAGE_UNSUPPORTED" ->
                "Browser storage is unavailable. Please use the main Continue with Google button."
            code == "ERROR_TOO_MANY_REQUESTS" ->
                "Too many attempts. Please wait a moment and try again."
            else -> msg.takeIf { it.isNotBlank() && it.length <= 220 }
                ?: "Authentication failed. Please try again."
        }
    }
}
