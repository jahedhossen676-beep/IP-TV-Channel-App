package com.example.data.repository

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.example.R
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import java.security.MessageDigest

data class AuthDiagnosticReport(
    val packageName: String,
    val androidVersion: String,
    val apiLevel: Int,
    val deviceModel: String,
    val isLikelyEmulator: Boolean,
    val playServicesStatus: String,
    val isPlayServicesAvailable: Boolean,
    val webClientIdConfigured: Boolean,
    val signingSha1: String,
    val signingSha256: String,
    val lastAuthEvent: String
) {
    fun toPlainTextReport(): String = buildString {
        appendLine("IP TV Channel — Google Auth Diagnostics")
        appendLine("Environment: ${if (isLikelyEmulator) "Emulator / Preview" else "Real Android Device"}")
        appendLine("Device: $deviceModel")
        appendLine("Android: $androidVersion (API $apiLevel)")
        appendLine("Package: $packageName")
        appendLine("Google Play Services: $playServicesStatus")
        appendLine("Web OAuth Client ID: ${if (webClientIdConfigured) "Configured" else "Missing"}")
        appendLine("APK SHA-1: $signingSha1")
        appendLine("APK SHA-256: $signingSha256")
        appendLine("Last Auth Status: $lastAuthEvent")
    }.trim()
}

object AuthDiagnostics {

    @Volatile
    var lastAuthEvent: String = "No sign-in attempt yet"
        private set

    fun recordEvent(event: String) {
        // Store short diagnostic category only — never passwords, tokens, or PII
        lastAuthEvent = event.take(160)
    }

    fun isPlayServicesAvailable(context: Context): Boolean {
        return try {
            GoogleApiAvailability.getInstance()
                .isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
        } catch (_: Throwable) {
            false
        }
    }

    fun playServicesStatusLabel(context: Context): String {
        return try {
            val api = GoogleApiAvailability.getInstance()
            when (val code = api.isGooglePlayServicesAvailable(context)) {
                ConnectionResult.SUCCESS -> "Available"
                ConnectionResult.SERVICE_VERSION_UPDATE_REQUIRED -> "Update Required"
                ConnectionResult.SERVICE_DISABLED -> "Disabled"
                ConnectionResult.SERVICE_MISSING -> "Missing"
                ConnectionResult.SERVICE_INVALID -> "Invalid / Unverified"
                else -> "Unavailable (code $code)"
            }
        } catch (_: Throwable) {
            "Unavailable"
        }
    }

    fun isLikelyEmulator(): Boolean {
        val fingerprint = Build.FINGERPRINT.orEmpty().lowercase()
        val model = Build.MODEL.orEmpty().lowercase()
        val manufacturer = Build.MANUFACTURER.orEmpty().lowercase()
        val hardware = Build.HARDWARE.orEmpty().lowercase()
        val product = Build.PRODUCT.orEmpty().lowercase()
        return fingerprint.startsWith("generic") ||
            fingerprint.startsWith("unknown") ||
            fingerprint.contains("emu") ||
            model.contains("google_sdk") ||
            model.contains("emulator") ||
            model.contains("android sdk built for") ||
            manufacturer.contains("genymotion") ||
            hardware.contains("goldfish") ||
            hardware.contains("ranchu") ||
            product.contains("sdk_gphone") ||
            product.contains("vbox86p")
    }

    /**
     * Resolves Firebase's real Web OAuth Client ID (client_type 3).
     * Prefers the Google Services plugin-generated `default_web_client_id` when
     * `google-services.json` is present, and falls back to `firebase_default_web_client_id`
     * so CI/GitHub builds compile cleanly even when `google-services.json` is absent.
     */
    @SuppressLint("DiscouragedApi")
    fun resolveWebClientId(context: Context): String? {
        val generatedResId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName
        )
        if (generatedResId != 0) {
            val fromPlugin = runCatching { context.getString(generatedResId).trim() }.getOrNull()
            if (!fromPlugin.isNullOrBlank()) return fromPlugin
        }
        return runCatching {
            context.getString(R.string.firebase_default_web_client_id)
                .trim()
                .takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    fun inspect(context: Context): AuthDiagnosticReport {
        val playStatus = playServicesStatusLabel(context)
        val playOk = isPlayServicesAvailable(context)
        val webClientConfigured = !resolveWebClientId(context).isNullOrBlank()
        val (sha1, sha256) = readSigningFingerprints(context)
        return AuthDiagnosticReport(
            packageName = context.packageName,
            androidVersion = Build.VERSION.RELEASE ?: "Unknown",
            apiLevel = Build.VERSION.SDK_INT,
            deviceModel = "${Build.MANUFACTURER.orEmpty()} ${Build.MODEL.orEmpty()}".trim().ifEmpty { "Unknown" },
            isLikelyEmulator = isLikelyEmulator(),
            playServicesStatus = playStatus,
            isPlayServicesAvailable = playOk,
            webClientIdConfigured = webClientConfigured,
            signingSha1 = sha1,
            signingSha256 = sha256,
            lastAuthEvent = lastAuthEvent
        )
    }

    private fun readSigningFingerprints(context: Context): Pair<String, String> {
        return try {
            val pm = context.packageManager
            val certBytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
                val signingInfo = info.signingInfo
                val sigs = if (signingInfo?.hasMultipleSigners() == true) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo?.signingCertificateHistory
                }
                sigs?.firstOrNull()?.toByteArray()
            } else {
                @Suppress("DEPRECATION")
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
                @Suppress("DEPRECATION")
                info.signatures?.firstOrNull()?.toByteArray()
            }
            if (certBytes == null) {
                "Unavailable" to "Unavailable"
            } else {
                hashBytes(certBytes, "SHA-1") to hashBytes(certBytes, "SHA-256")
            }
        } catch (_: Throwable) {
            "Unavailable" to "Unavailable"
        }
    }

    private fun hashBytes(input: ByteArray, algorithm: String): String {
        val digest = MessageDigest.getInstance(algorithm).digest(input)
        return digest.joinToString(":") { byte -> "%02X".format(byte) }
    }
}
