package com.example.security

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.MessageDigest
import java.security.SecureRandom

enum class AppLockMethod(val key: String, val label: String) {
    NONE("none", "Off"),
    PIN("pin", "PIN Code"),
    PATTERN("pattern", "Pattern Lock"),
    BIOMETRIC("biometric", "Fingerprint / Biometric");

    companion object {
        fun fromKey(key: String?): AppLockMethod {
            val normalized = key?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.key == normalized } ?: NONE
        }
    }
}

data class AppLockSettings(
    val enabled: Boolean = false,
    val method: AppLockMethod = AppLockMethod.NONE,
    val pinHash: String = "",
    val patternHash: String = "",
    val biometricEnabled: Boolean = false,
    val lockOnBackground: Boolean = true
) {
    val hasPin: Boolean get() = pinHash.isNotBlank() && pinHash.contains(':')
    val hasPattern: Boolean get() = patternHash.isNotBlank() && patternHash.contains(':')

    val hasConfiguredCredential: Boolean
        get() = when (method) {
            AppLockMethod.PIN -> hasPin
            AppLockMethod.PATTERN -> hasPattern
            AppLockMethod.BIOMETRIC -> biometricEnabled || hasPin || hasPattern
            AppLockMethod.NONE -> false
        }

    val isEffectivelyActive: Boolean
        get() = enabled && method != AppLockMethod.NONE && hasConfiguredCredential
}

enum class BiometricStatus(val available: Boolean, val userMessage: String) {
    AVAILABLE(true, "Fingerprint / Biometric is ready on this device."),
    NO_HARDWARE(false, "No biometric sensor found on this device."),
    HARDWARE_UNAVAILABLE(false, "Biometric sensor is temporarily unavailable."),
    NONE_ENROLLED(false, "Please enroll a fingerprint or screen biometric in phone Settings first."),
    UNAVAILABLE(false, "Biometric authentication is not supported on this device.")
}

object AppLockManager {

    const val MIN_PIN_LENGTH = 4
    const val MAX_PIN_LENGTH = 6
    const val MIN_PATTERN_DOTS = 4
    const val MAX_PATTERN_DOTS = 9
    private const val SALT_BYTES = 16
    private const val HASH_ALGORITHM = "SHA-256"
    private const val PBKDF2_SHA256_ALGO = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_SHA1_ALGO = "PBKDF2WithHmacSHA1"
    private const val PBKDF2_PREFIX_SHA256 = "pbkdf2_sha256"
    private const val PBKDF2_PREFIX_SHA1 = "pbkdf2_sha1"
    const val PBKDF2_ITERATIONS = 100_000
    private const val DERIVED_KEY_BITS = 256

    private val secureRandom = SecureRandom()

    fun isValidPin(pin: String): Boolean =
        pin.length in MIN_PIN_LENGTH..MAX_PIN_LENGTH && pin.all { it.isDigit() }

    fun validatePin(pin: String): String? = when {
        pin.isEmpty() -> "Please enter a PIN code."
        !pin.all { it.isDigit() } -> "PIN must contain only numbers (0–9)."
        pin.length < MIN_PIN_LENGTH -> "PIN must be at least $MIN_PIN_LENGTH digits."
        pin.length > MAX_PIN_LENGTH -> "PIN cannot exceed $MAX_PIN_LENGTH digits."
        else -> null
    }

    fun isValidPattern(dots: List<Int>): Boolean =
        dots.size in MIN_PATTERN_DOTS..MAX_PATTERN_DOTS &&
            dots.all { it in 0 until MAX_PATTERN_DOTS } &&
            dots.distinct().size == dots.size

    fun validatePattern(dots: List<Int>): String? = when {
        dots.size < MIN_PATTERN_DOTS -> "Connect at least $MIN_PATTERN_DOTS dots."
        dots.any { it !in 0 until MAX_PATTERN_DOTS } -> "Invalid pattern node detected."
        dots.distinct().size != dots.size -> "Pattern cannot repeat the same dot."
        else -> null
    }

    fun encodePattern(dots: List<Int>): String = dots.joinToString("-")

    /**
     * Hashes a credential (PIN or encoded Pattern) using PBKDF2-HMAC-SHA256 (100,000 iterations)
     * with a random 16-byte per-credential salt (API 24-25 falls back to PBKDF2-HMAC-SHA1).
     * Raw secrets are never persisted to disk or written to Logcat.
     */
    fun hashSecret(secret: String, explicitSaltBytes: ByteArray? = null): String {
        val salt = explicitSaltBytes?.copyOf() ?: ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val (prefix, digest) = computePbkdf2Hash(salt, secret, PBKDF2_ITERATIONS)
        return "$prefix:$PBKDF2_ITERATIONS:${salt.toHex()}:${digest.toHex()}"
    }

    /**
     * Returns true if the stored hash uses a slow password-based KDF (PBKDF2) rather than
     * the legacy single-pass salted SHA-256 format.
     */
    fun isStrongKdfHash(storedRecord: String): Boolean =
        storedRecord.startsWith("$PBKDF2_PREFIX_SHA256:") ||
            storedRecord.startsWith("$PBKDF2_PREFIX_SHA1:")

    /**
     * Verifies a candidate credential against either:
     *  - Current PBKDF2 record: "$algo:$iterations:$saltHex:$hashHex"
     *  - Legacy salted SHA-256 record: "$saltHex:$hashHex"
     * Uses constant-time byte comparison to resist timing attacks.
     */
    fun verifySecret(candidate: String, storedRecord: String): Boolean {
        if (candidate.isEmpty() || storedRecord.isBlank()) return false
        val parts = storedRecord.split(':')
        return when (parts.size) {
            4 -> {
                val algoPrefix = parts[0]
                val iterations = parts[1].toIntOrNull() ?: return false
                if (iterations !in 1_000..1_000_000) return false
                val salt = parts[2].fromHexOrNull() ?: return false
                val expectedHash = parts[3].fromHexOrNull() ?: return false
                if (salt.isEmpty() || expectedHash.isEmpty()) return false
                val jcaAlgo = when (algoPrefix) {
                    PBKDF2_PREFIX_SHA256 -> PBKDF2_SHA256_ALGO
                    PBKDF2_PREFIX_SHA1 -> PBKDF2_SHA1_ALGO
                    else -> return false
                }
                val actualHash = runCatching {
                    derivePbkdf2Bytes(jcaAlgo, salt, candidate, iterations, expectedHash.size * 8)
                }.getOrNull() ?: return false
                MessageDigest.isEqual(expectedHash, actualHash)
            }
            2 -> {
                // Backward-compatible verification for legacy single-pass salted SHA-256 records
                val salt = parts[0].fromHexOrNull() ?: return false
                val expectedHash = parts[1].fromHexOrNull() ?: return false
                if (salt.isEmpty() || expectedHash.isEmpty()) return false
                val actualHash = computeLegacySaltedSha256(salt, candidate)
                MessageDigest.isEqual(expectedHash, actualHash)
            }
            else -> false
        }
    }

    fun hashPin(pin: String): String {
        require(isValidPin(pin)) { "PIN must be $MIN_PIN_LENGTH-$MAX_PIN_LENGTH digits." }
        return hashSecret(pin)
    }

    fun verifyPin(candidatePin: String, storedHash: String): Boolean =
        isValidPin(candidatePin) && verifySecret(candidatePin, storedHash)

    fun hashPattern(dots: List<Int>): String {
        require(isValidPattern(dots)) { "Pattern must connect at least $MIN_PATTERN_DOTS unique dots." }
        return hashSecret(encodePattern(dots))
    }

    fun verifyPattern(candidateDots: List<Int>, storedHash: String): Boolean =
        isValidPattern(candidateDots) && verifySecret(encodePattern(candidateDots), storedHash)

    fun checkBiometricStatus(context: Context): BiometricStatus {
        val manager = BiometricManager.from(context)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        return when (manager.canAuthenticate(authenticators)) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricStatus.AVAILABLE
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> BiometricStatus.NO_HARDWARE
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> BiometricStatus.HARDWARE_UNAVAILABLE
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricStatus.NONE_ENROLLED
            else -> BiometricStatus.UNAVAILABLE
        }
    }

    fun showBiometricPrompt(
        activity: FragmentActivity,
        title: String = "Unlock IP TV Channel",
        subtitle: String = "Use your fingerprint or biometric to continue",
        negativeButtonText: String = "Cancel",
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
        onCancelled: () -> Unit = {}
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText(negativeButtonText)
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK
            )
            .build()

        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    when (errorCode) {
                        BiometricPrompt.ERROR_USER_CANCELED,
                        BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                        BiometricPrompt.ERROR_CANCELED -> onCancelled()
                        else -> onError(errString.toString().ifBlank { "Biometric authentication failed." })
                    }
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    // Prompt stays open so the user can retry their finger.
                }
            }
        )
        runCatching { prompt.authenticate(promptInfo) }
            .onFailure { err ->
                onError(err.localizedMessage ?: "Unable to launch biometric prompt.")
            }
    }

    private fun computePbkdf2Hash(salt: ByteArray, secret: String, iterations: Int): Pair<String, ByteArray> =
        runCatching {
            PBKDF2_PREFIX_SHA256 to derivePbkdf2Bytes(PBKDF2_SHA256_ALGO, salt, secret, iterations, DERIVED_KEY_BITS)
        }.getOrElse {
            PBKDF2_PREFIX_SHA1 to derivePbkdf2Bytes(PBKDF2_SHA1_ALGO, salt, secret, iterations, DERIVED_KEY_BITS)
        }

    private fun derivePbkdf2Bytes(
        algorithm: String,
        salt: ByteArray,
        secret: String,
        iterations: Int,
        keyBits: Int
    ): ByteArray {
        val chars = secret.toCharArray()
        val spec = javax.crypto.spec.PBEKeySpec(chars, salt, iterations, keyBits)
        return try {
            javax.crypto.SecretKeyFactory.getInstance(algorithm).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }

    private fun computeLegacySaltedSha256(salt: ByteArray, secret: String): ByteArray {
        val md = MessageDigest.getInstance(HASH_ALGORITHM)
        md.update(salt)
        md.update(secret.toByteArray(Charsets.UTF_8))
        return md.digest()
    }

    private fun ByteArray.toHex(): String = buildString(size * 2) {
        for (b in this@toHex) {
            val v = b.toInt() and 0xFF
            append(HEX_CHARS[v ushr 4])
            append(HEX_CHARS[v and 0x0F])
        }
    }

    private fun String.fromHexOrNull(): ByteArray? {
        if (length == 0 || length % 2 != 0) return null
        val out = ByteArray(length / 2)
        for (i in out.indices) {
            val hi = Character.digit(this[i * 2], 16)
            val lo = Character.digit(this[i * 2 + 1], 16)
            if (hi == -1 || lo == -1) return null
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }

    private const val HEX_CHARS = "0123456789abcdef"
}
