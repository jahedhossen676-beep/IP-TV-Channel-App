package com.example.data.repository

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.ui.screens.auth.AuthErrorMapper
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthWebException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.auth.userProfileChangeRequest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private val webOAuthInFlight = AtomicBoolean(false)

fun isGoogleWebOAuthInFlight(): Boolean = webOAuthInFlight.get()

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun formatSanitizedCredentialError(e: GetCredentialException): String {
    val raw = e.errorMessage?.toString().orEmpty()
        .replace(Regex("[\\w.%+-]+@[\\w.-]+\\.[A-Za-z]{2,}"), "[redacted-email]")
        .replace(Regex("[A-Za-z0-9_-]{32,}"), "[redacted]")
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(90)
    return if (raw.isNotBlank()) "${e.type}: $raw" else e.type
}

fun FirebaseUser.resolveEmailAddress(): String =
    email?.takeIf { it.isNotBlank() }
        ?: providerData.firstOrNull { !it.email.isNullOrBlank() }?.email
        ?: ""

fun FirebaseUser.resolveDisplayName(): String =
    displayName?.takeIf { it.isNotBlank() }
        ?: providerData.firstOrNull { !it.displayName.isNullOrBlank() }?.displayName
        ?: resolveEmailAddress().substringBefore("@").takeIf { it.isNotBlank() }
        ?: "IP TV Viewer"

fun FirebaseUser.resolvePhotoUrlString(): String =
    photoUrl?.toString()?.takeIf { it.isNotBlank() }
        ?: providerData.firstOrNull { it.photoUrl != null }?.photoUrl?.toString()
        ?: ""

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

/**
 * Silent single-call startup check for returning users who already authorized this app.
 * Never chains a second Credential Manager popup automatically to avoid Android 11-16
 * dialog collisions or One Tap cooldown suppression.
 */
fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope,
    onNeedsAccountPicker: () -> Unit = onUnauthenticated
) {
    if (FirebaseApp.getApps(context).isEmpty()) {
        AuthDiagnostics.recordEvent("FirebaseApp not initialized")
        onUnauthenticated()
        return
    }
    if (runCatching { Firebase.auth.currentUser }.getOrNull() != null) {
        AuthDiagnostics.recordEvent("Active Firebase session restored")
        onAuthSuccess()
        return
    }
    if (!AuthDiagnostics.isPlayServicesAvailable(context)) {
        val status = AuthDiagnostics.playServicesStatusLabel(context)
        AuthDiagnostics.recordEvent("Play Services unavailable ($status)")
        onUnauthenticated()
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = AuthDiagnostics.resolveWebClientId(context) ?: run {
        AuthDiagnostics.recordEvent("default_web_client_id missing")
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
    scope.launch {
        try {
            val response = withTimeoutOrNull(8_000L) {
                credentialManager.getCredential(activity, request)
            }
            if (response == null) {
                AuthDiagnostics.recordEvent("Auto sign-in timed out")
                onUnauthenticated()
                return@launch
            }
            val cred = response.credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                AuthDiagnostics.recordEvent("Auto sign-in succeeded")
                onAuthSuccess()
            } else {
                onNeedsAccountPicker()
            }
        } catch (e: NoCredentialException) {
            AuthDiagnostics.recordEvent("No pre-authorized account yet")
            onNeedsAccountPicker()
        } catch (e: GetCredentialCancellationException) {
            AuthDiagnostics.recordEvent("Auto sign-in dismissed")
            Log.w("Auth", "Auto Google Sign-In cancelled or dismissed")
            onUnauthenticated()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AuthDiagnostics.recordEvent("Auto sign-in skipped (${e.javaClass.simpleName})")
            Log.w("Auth", "Auto sign-in unavailable: ${e.javaClass.simpleName}")
            onUnauthenticated()
        }
    }
}

/**
 * Interactive 3-tier Google Account Sign-In for Android 11-16+:
 * 1) Verifies Google Play Services availability (falls back to Web OAuth if missing/outdated).
 * 2) Requests GetSignInWithGoogleOption (official Google sheet, bypasses One Tap cooldown).
 * 3) On NoCredentialException, tries GetGoogleIdOption(filterByAuthorizedAccounts = false)
 *    for OEM Android 11-13 ROM compatibility.
 * 4) If still no device credentials or provider unsupported, automatically opens Firebase's
 *    official Google Web OAuth account chooser (prompt=select_account) so real Gmail login
 *    works even on emulators or devices where Credential Manager returns "No accounts found".
 */
fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {},
    fallbackToWebOAuth: Boolean = true,
    onFallbackInfo: (String) -> Unit = {},
    onPreviewNoAccounts: (() -> Unit)? = null
) {
    val activity = context.findActivity() ?: run {
        AuthDiagnostics.recordEvent("Missing Activity context")
        onAuthError("Unable to launch Google Sign-In without an Activity context.")
        return
    }

    if (!AuthDiagnostics.isPlayServicesAvailable(context)) {
        val status = AuthDiagnostics.playServicesStatusLabel(context)
        AuthDiagnostics.recordEvent("Google Play Services: $status")
        if (AuthDiagnostics.isLikelyEmulator() && onPreviewNoAccounts != null) {
            onFallbackInfo("AI Studio Preview has Google Play Services '$status' and no saved phone accounts. Use Guest Mode, Email Login, or test Google Sign-In on a real phone.")
            onPreviewNoAccounts()
        } else if (fallbackToWebOAuth) {
            onFallbackInfo("Google Play Services status: $status. Opening Google Web Sign-In instead.")
            onGoogleWebSignInClicked(
                context = context,
                loginHintEmail = null,
                onAuthSuccess = onAuthSuccess,
                onAuthError = onAuthError,
                onAuthCancelled = onAuthCancelled,
                scope = scope
            )
        } else {
            onAuthError("Google Play Services is $status on this device. Please update Play Services or use Web Sign-In.")
        }
        return
    }

    val clientId = AuthDiagnostics.resolveWebClientId(context) ?: run {
        AuthDiagnostics.recordEvent("default_web_client_id missing")
        if (fallbackToWebOAuth) {
            onGoogleWebSignInClicked(
                context = context,
                loginHintEmail = null,
                onAuthSuccess = onAuthSuccess,
                onAuthError = onAuthError,
                onAuthCancelled = onAuthCancelled,
                scope = scope
            )
        } else {
            onAuthError("Google Sign-In configuration missing (default_web_client_id).")
        }
        return
    }

    scope.launch {
        try {
            // Tier 1: Official Sign-In with Google dialog (one option per request)
            val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
            val primaryRequest = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()
            val cred = try {
                withTimeoutOrNull(25_000L) {
                    credentialManager.getCredential(activity, primaryRequest).credential
                } ?: run {
                    AuthDiagnostics.recordEvent("Google Credential sheet timed out")
                    null
                }
            } catch (primaryNoCred: NoCredentialException) {
                // Tier 2: Discover all device Google accounts on OEM Android 11-13 ROMs
                val detail = formatSanitizedCredentialError(primaryNoCred)
                AuthDiagnostics.recordEvent("Tier 1 $detail; retrying all-accounts query")
                Log.w("Auth", "Primary Google sheet returned NoCredentialException; trying GetGoogleIdOption(filter=false)")
                val allAccountsOption = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(clientId)
                    .setAutoSelectEnabled(false)
                    .build()
                val secondaryRequest = GetCredentialRequest.Builder()
                    .addCredentialOption(allAccountsOption)
                    .build()
                withTimeoutOrNull(25_000L) {
                    credentialManager.getCredential(activity, secondaryRequest).credential
                }
            }

            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val authResult = withTimeoutOrNull(25_000L) {
                    Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
                }
                if (authResult?.user != null) {
                    AuthDiagnostics.recordEvent("Credential Manager sign-in succeeded")
                    onAuthSuccess()
                } else {
                    AuthDiagnostics.recordEvent("Firebase Google signIn timed out")
                    onAuthError("Google Sign-In timed out while contacting Firebase. Please check your internet connection and retry.")
                }
            } else if (fallbackToWebOAuth) {
                AuthDiagnostics.recordEvent("Unexpected credential type; falling back to Web OAuth")
                onGoogleWebSignInClicked(
                    context = context,
                    loginHintEmail = null,
                    onAuthSuccess = onAuthSuccess,
                    onAuthError = onAuthError,
                    onAuthCancelled = onAuthCancelled,
                    scope = scope
                )
            } else {
                onAuthError("Unexpected credential type returned by Google.")
            }
        } catch (e: GetCredentialCancellationException) {
            AuthDiagnostics.recordEvent("Google Sign-In cancelled by user")
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed")
            onAuthCancelled()
        } catch (e: CancellationException) {
            throw e
        } catch (e: NoCredentialException) {
            val detail = formatSanitizedCredentialError(e)
            if (AuthDiagnostics.isLikelyEmulator()) {
                AuthDiagnostics.recordEvent("Preview/Emulator $detail (expected Preview limit; no phone Gmail)")
                Log.w("Auth", "Preview/Emulator has no saved Google accounts (expected environment limitation)")
                if (onPreviewNoAccounts != null) {
                    onFallbackInfo("AI Studio Preview does not include your phone's Google accounts (Preview limit, not an app bug). Use Guest Mode, Email Login, or try Web Sign-In.")
                    onPreviewNoAccounts()
                } else if (fallbackToWebOAuth) {
                    onFallbackInfo("Preview/Emulator environment has no saved device Gmail. Opening Google Web Sign-In.")
                    onGoogleWebSignInClicked(
                        context = context,
                        loginHintEmail = null,
                        onAuthSuccess = onAuthSuccess,
                        onAuthError = onAuthError,
                        onAuthCancelled = onAuthCancelled,
                        scope = scope
                    )
                } else {
                    onAuthError("No Google accounts found in AI Studio Preview. Use Guest Mode or test on a real Android phone.")
                }
            } else {
                AuthDiagnostics.recordEvent("Tier 2 $detail (check SHA-1 / Play Services / device Gmail)")
                Log.w("Auth", "No Google accounts returned by Credential Manager; using Web OAuth fallback")
                if (fallbackToWebOAuth) {
                    onFallbackInfo("Credential Manager reported no matching device accounts. Opening Google's official Web Sign-In.")
                    onGoogleWebSignInClicked(
                        context = context,
                        loginHintEmail = null,
                        onAuthSuccess = onAuthSuccess,
                        onAuthError = onAuthError,
                        onAuthCancelled = onAuthCancelled,
                        scope = scope
                    )
                } else {
                    onAuthError("No Google accounts were returned on this device. Open 'Login Help & Diagnostics' to verify Play Services and SHA-1, or use Web Sign-In.")
                }
            }
        } catch (e: GetCredentialProviderConfigurationException) {
            val detail = formatSanitizedCredentialError(e)
            AuthDiagnostics.recordEvent("Provider config: $detail")
            Log.w("Auth", "Credential provider misconfigured; using Web OAuth fallback")
            if (fallbackToWebOAuth) {
                onFallbackInfo("Device credential provider is outdated or unavailable. Opening Google Web Sign-In.")
                onGoogleWebSignInClicked(
                    context = context,
                    loginHintEmail = null,
                    onAuthSuccess = onAuthSuccess,
                    onAuthError = onAuthError,
                    onAuthCancelled = onAuthCancelled,
                    scope = scope
                )
            } else {
                onAuthError("Google Play Services Credential Provider is unavailable. Please update Google Play Services.")
            }
        } catch (e: GetCredentialUnsupportedException) {
            val detail = formatSanitizedCredentialError(e)
            AuthDiagnostics.recordEvent("Unsupported: $detail")
            Log.w("Auth", "Credential Manager unsupported; using Web OAuth fallback")
            if (fallbackToWebOAuth) {
                onFallbackInfo("This device does not support Credential Manager sheets. Opening Google Web Sign-In.")
                onGoogleWebSignInClicked(
                    context = context,
                    loginHintEmail = null,
                    onAuthSuccess = onAuthSuccess,
                    onAuthError = onAuthError,
                    onAuthCancelled = onAuthCancelled,
                    scope = scope
                )
            } else {
                onAuthError("Credential Manager is not supported on this device. Please use Google Web Sign-In.")
            }
        } catch (e: GetCredentialException) {
            val detail = formatSanitizedCredentialError(e)
            AuthDiagnostics.recordEvent("Credential error: $detail")
            Log.w("Auth", "Credential Manager exception (${e.javaClass.simpleName}); using Web OAuth fallback")
            if (fallbackToWebOAuth) {
                onFallbackInfo("Could not open device account sheet. Opening Google Web Sign-In.")
                onGoogleWebSignInClicked(
                    context = context,
                    loginHintEmail = null,
                    onAuthSuccess = onAuthSuccess,
                    onAuthError = onAuthError,
                    onAuthCancelled = onAuthCancelled,
                    scope = scope
                )
            } else {
                onAuthError("Google Sign-In could not complete (${e.type}). Please try Web Sign-In.")
            }
        } catch (e: Exception) {
            AuthDiagnostics.recordEvent("Sign-in error (${e.javaClass.simpleName})")
            Log.w("Auth", "Google Sign-In fallback triggered (${e.javaClass.simpleName})")
            if (fallbackToWebOAuth) {
                onFallbackInfo("Could not open device account sheet. Opening Google Web Sign-In.")
                onGoogleWebSignInClicked(
                    context = context,
                    loginHintEmail = null,
                    onAuthSuccess = onAuthSuccess,
                    onAuthError = onAuthError,
                    onAuthCancelled = onAuthCancelled,
                    scope = scope
                )
            } else {
                onAuthError(
                    AuthErrorMapper.mapErrorMessage(
                        errorCode = (e as? FirebaseAuthException)?.errorCode,
                        rawMessage = e.localizedMessage
                    )
                )
            }
        }
    }
}

fun onGoogleWebSignInClicked(
    context: Context,
    loginHintEmail: String? = null,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: () -> Unit = {},
    scope: CoroutineScope
) {
    val activity = context.findActivity() ?: run {
        AuthDiagnostics.recordEvent("Web OAuth missing Activity context")
        onAuthError("Unable to launch Google Sign-In without an Activity context.")
        return
    }
    val providerBuilder = OAuthProvider.newBuilder("google.com")
        .setScopes(listOf("email", "profile"))
        .addCustomParameter("prompt", "select_account")
    if (!loginHintEmail.isNullOrBlank()) {
        providerBuilder.addCustomParameter("login_hint", loginHintEmail.trim())
    }
    val provider = providerBuilder.build()

    scope.launch {
        webOAuthInFlight.set(true)
        try {
            val pending = Firebase.auth.pendingAuthResult
            val result = withTimeoutOrNull(90_000L) {
                if (pending != null) {
                    runCatching { pending.await() }.getOrNull()
                        ?.takeIf { it.user != null }
                        ?: Firebase.auth.startActivityForSignInWithProvider(activity, provider).await()
                } else {
                    Firebase.auth.startActivityForSignInWithProvider(activity, provider).await()
                }
            }
            if (result == null) {
                AuthDiagnostics.recordEvent("Google Web OAuth timed out")
                onAuthError("Google Sign-In timed out. Please try again.")
            } else if (result.user != null) {
                AuthDiagnostics.recordEvent("Google Web OAuth sign-in succeeded")
                onAuthSuccess()
            } else {
                AuthDiagnostics.recordEvent("Google Web OAuth returned null user")
                onAuthError("Google Sign-In did not return an account.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: ActivityNotFoundException) {
            AuthDiagnostics.recordEvent("No browser available for Web OAuth")
            onAuthError("No web browser or Google Sign-In handler found on this device. Please install Chrome or enable Google Play Services.")
        } catch (e: FirebaseAuthWebException) {
            val msg = e.localizedMessage ?: e.message ?: "Google Sign-In failed"
            if (
                e.errorCode == "ERROR_WEB_CONTEXT_CANCELED" ||
                msg.contains("cancel", ignoreCase = true) ||
                msg.contains("closed", ignoreCase = true)
            ) {
                AuthDiagnostics.recordEvent("Google Web OAuth cancelled")
                Log.w("Auth", "Google Web OAuth cancelled or dismissed")
                onAuthCancelled()
            } else {
                AuthDiagnostics.recordEvent("Google Web OAuth error (${e.errorCode})")
                Log.w("Auth", "Google Web OAuth error (${e.errorCode})")
                onAuthError(
                    AuthErrorMapper.mapErrorMessage(
                        errorCode = e.errorCode,
                        rawMessage = msg
                    )
                )
            }
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Google Sign-In failed"
            if (msg.contains("cancel", ignoreCase = true) || msg.contains("closed", ignoreCase = true)) {
                AuthDiagnostics.recordEvent("Google Web OAuth cancelled")
                Log.w("Auth", "Google Web OAuth cancelled or dismissed")
                onAuthCancelled()
            } else {
                val code = (e as? FirebaseAuthException)?.errorCode
                AuthDiagnostics.recordEvent("Google Web OAuth error (${code ?: e.javaClass.simpleName})")
                Log.e("Auth", "Google Web OAuth sign-in failed: ${e.javaClass.simpleName}")
                onAuthError(
                    AuthErrorMapper.mapErrorMessage(
                        errorCode = code,
                        rawMessage = msg
                    )
                )
            }
        } finally {
            webOAuthInFlight.set(false)
        }
    }
}

fun signInWithEmailHelper(
    context: Context,
    email: String,
    password: String,
    scope: CoroutineScope,
    onSuccess: () -> Unit,
    onProviderNotice: (String) -> Unit,
    onError: (String) -> Unit
) {
    if (FirebaseApp.getApps(context).isEmpty()) {
        onProviderNotice(
            "Email/Password sign-in requires Firebase setup and enabling Email/Password in Firebase Console."
        )
        return
    }
    val cleanEmail = email.trim()
    scope.launch {
        try {
            val result = withTimeoutOrNull(25_000L) {
                Firebase.auth.signInWithEmailAndPassword(cleanEmail, password).await()
            }
            if (result == null) {
                AuthDiagnostics.recordEvent("Email sign-in timed out")
                onError("Sign-in timed out. Please check your internet connection and try again.")
            } else if (result.user != null) {
                AuthDiagnostics.recordEvent("Email/Password sign-in succeeded")
                onSuccess()
            } else {
                onError("Could not complete sign-in. Please try again.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val code = (e as? FirebaseAuthException)?.errorCode
            val mapped = AuthErrorMapper.mapErrorMessage(code, e.localizedMessage)
            AuthDiagnostics.recordEvent("Email sign-in failed (${code ?: e.javaClass.simpleName})")
            if (code == "ERROR_OPERATION_NOT_ALLOWED") {
                onProviderNotice(mapped)
            } else {
                onError(mapped)
            }
        }
    }
}

fun createAccountWithEmailHelper(
    context: Context,
    fullName: String,
    email: String,
    password: String,
    scope: CoroutineScope,
    onSuccess: () -> Unit,
    onProviderNotice: (String) -> Unit,
    onError: (String) -> Unit
) {
    if (FirebaseApp.getApps(context).isEmpty()) {
        onProviderNotice(
            "Email/Password registration requires Firebase setup and enabling Email/Password in Firebase Console."
        )
        return
    }
    val cleanEmail = email.trim()
    val cleanName = fullName.trim()
    scope.launch {
        try {
            val result = withTimeoutOrNull(25_000L) {
                Firebase.auth.createUserWithEmailAndPassword(cleanEmail, password).await()
            }
            if (result == null) {
                AuthDiagnostics.recordEvent("Email signup timed out")
                onError("Account creation timed out. Please check your internet connection and try again.")
                return@launch
            }
            val user = result.user
            if (user != null) {
                if (cleanName.isNotEmpty()) {
                    runCatching {
                        user.updateProfile(
                            userProfileChangeRequest { displayName = cleanName }
                        ).await()
                    }
                }
                AuthDiagnostics.recordEvent("Email/Password account created")
                onSuccess()
            } else {
                onError("Could not create account. Please try again.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val code = (e as? FirebaseAuthException)?.errorCode
            val mapped = AuthErrorMapper.mapErrorMessage(code, e.localizedMessage)
            AuthDiagnostics.recordEvent("Email signup failed (${code ?: e.javaClass.simpleName})")
            if (code == "ERROR_OPERATION_NOT_ALLOWED") {
                onProviderNotice(mapped)
            } else {
                onError(mapped)
            }
        }
    }
}

fun sendPasswordResetEmailHelper(
    email: String,
    scope: CoroutineScope,
    onSuccess: (String) -> Unit,
    onError: (String) -> Unit
) {
    val cleanEmail = email.trim()
    scope.launch {
        try {
            val completed = withTimeoutOrNull(25_000L) {
                Firebase.auth.sendPasswordResetEmail(cleanEmail).await()
                true
            } ?: false
            if (!completed) {
                AuthDiagnostics.recordEvent("Password reset timed out")
                onError("Password reset request timed out. Please check your internet connection and try again.")
                return@launch
            }
            AuthDiagnostics.recordEvent("Password reset email requested")
            onSuccess("Password reset link sent to $cleanEmail. Please check your inbox and spam folder.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val code = (e as? FirebaseAuthException)?.errorCode
            AuthDiagnostics.recordEvent("Password reset failed (${code ?: e.javaClass.simpleName})")
            onError(
                AuthErrorMapper.mapErrorMessage(
                    errorCode = code,
                    rawMessage = e.localizedMessage
                )
            )
        }
    }
}

fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onBeforeSignOut: (suspend () -> Unit)? = null,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                onBeforeSignOut?.let { cleanup ->
                    runCatching { cleanup() }
                        .onFailure { Log.w("Auth", "Pre-signout cleanup warning: ${it.javaClass.simpleName}") }
                }
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
                AuthDiagnostics.recordEvent("Signed out and credential state cleared")
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.javaClass.simpleName}")
            } finally {
                runCatching { Firebase.auth.signOut() }
                onSignOutComplete()
            }
        }
    }
}

data class PhoneOtpSession(
    val e164PhoneNumber: String,
    val verificationId: String,
    val resendToken: PhoneAuthProvider.ForceResendingToken?
)

fun sendPhoneOtpHelper(
    context: Context,
    e164PhoneNumber: String,
    resendToken: PhoneAuthProvider.ForceResendingToken? = null,
    scope: CoroutineScope,
    onCodeSent: (PhoneOtpSession) -> Unit,
    onAutoVerified: () -> Unit,
    onError: (String) -> Unit
) {
    if (FirebaseApp.getApps(context).isEmpty()) {
        onError("Firebase is not initialized in this build. Please install a valid APK or use Google Sign-In.")
        return
    }
    val activity = context.findActivity()
    if (activity == null) {
        onError("Unable to open phone verification in this screen state. Please retry.")
        return
    }

    val settled = AtomicBoolean(false)
    val timeoutJob = scope.launch {
        delay(35_000L)
        if (settled.compareAndSet(false, true)) {
            AuthDiagnostics.recordEvent("Phone OTP verification timed out (35s)")
            onError(
                "Phone verification timed out waiting for Play Integrity / reCAPTCHA or SMS server response. " +
                    "Verify your internet connection, ensure Chrome & Google Play Services are enabled, " +
                    "and check SHA-1/SHA-256 & Blaze/SMS Region settings in Firebase Console — or sign in with Google."
            )
        }
    }

    val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
        override fun onVerificationCompleted(credential: PhoneAuthCredential) {
            if (!settled.compareAndSet(false, true)) return
            timeoutJob.cancel()
            scope.launch {
                try {
                    val result = withTimeoutOrNull(25_000L) {
                        Firebase.auth.signInWithCredential(credential).await()
                    }
                    if (result?.user != null) {
                        AuthDiagnostics.recordEvent("Phone OTP auto-verified")
                        onAutoVerified()
                    } else {
                        AuthDiagnostics.recordEvent("Phone auto-verify timed out")
                        onError("Phone auto-verification timed out. Please try again.")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val code = (e as? FirebaseAuthException)?.errorCode
                    AuthDiagnostics.recordEvent("Phone auto-verify failed (${code ?: e.javaClass.simpleName})")
                    onError(AuthErrorMapper.mapErrorMessage(code, e.localizedMessage))
                }
            }
        }

        override fun onVerificationFailed(e: com.google.firebase.FirebaseException) {
            if (!settled.compareAndSet(false, true)) return
            timeoutJob.cancel()
            val code = (e as? FirebaseAuthException)?.errorCode
            val raw = e.localizedMessage ?: e.message ?: "Phone verification failed."
            val friendly = when {
                raw.contains("region", ignoreCase = true) && raw.contains("sms", ignoreCase = true) ->
                    "Real SMS OTP is disabled for this country/region in Firebase Console (Authentication → Settings → SMS Region Policy / Blaze Plan). Use Google Sign-In or a Firebase Test Phone Number."
                raw.contains("MissingActivityForRecaptcha", ignoreCase = true) ||
                    e.javaClass.simpleName.contains("MissingActivityForRecaptcha") ->
                    "reCAPTCHA verification requires an active browser/WebView (Chrome) on this device. Please try again or use Google Sign-In."
                code == "ERROR_OPERATION_NOT_ALLOWED" || raw.contains("operation is not allowed", ignoreCase = true) ->
                    "Phone OTP login is disabled or restricted in Firebase Console. Enable Authentication → Sign-in method → Phone (plus Blaze/SMS Region Policy for real BD SMS), or use Google Sign-In."
                code == "ERROR_APP_NOT_AUTHORIZED" ||
                    code == "ERROR_MISSING_CLIENT_IDENTIFIER" ||
                    raw.contains("app is not authorized", ignoreCase = true) ->
                    "This APK signature is not authorized in Firebase Console. Add BOTH SHA-1 and SHA-256 of your APK keystore in Firebase Project Settings."
                else -> AuthErrorMapper.mapErrorMessage(code, raw)
            }
            AuthDiagnostics.recordEvent("Phone OTP failed (${code ?: e.javaClass.simpleName})")
            Log.w("Auth", "Phone OTP verification failed (${code ?: e.javaClass.simpleName}): ${raw.take(140)}")
            onError(friendly)
        }

        override fun onCodeSent(
            verificationId: String,
            token: PhoneAuthProvider.ForceResendingToken
        ) {
            if (!settled.compareAndSet(false, true)) return
            timeoutJob.cancel()
            AuthDiagnostics.recordEvent("Phone OTP code sent")
            onCodeSent(
                PhoneOtpSession(
                    e164PhoneNumber = e164PhoneNumber,
                    verificationId = verificationId,
                    resendToken = token
                )
            )
        }
    }

    val builder = PhoneAuthOptions.newBuilder(Firebase.auth)
        .setPhoneNumber(e164PhoneNumber)
        .setTimeout(60L, TimeUnit.SECONDS)
        .setActivity(activity)
        .setCallbacks(callbacks)
    if (resendToken != null) {
        builder.setForceResendingToken(resendToken)
    }
    runCatching {
        PhoneAuthProvider.verifyPhoneNumber(builder.build())
    }.onFailure { err ->
        if (settled.compareAndSet(false, true)) {
            timeoutJob.cancel()
            val code = (err as? FirebaseAuthException)?.errorCode
            AuthDiagnostics.recordEvent("Phone verifyPhoneNumber exception (${err.javaClass.simpleName})")
            onError(AuthErrorMapper.mapErrorMessage(code, err.localizedMessage))
        }
    }
}

fun verifyPhoneOtpHelper(
    verificationId: String,
    otpCode: String,
    scope: CoroutineScope,
    onSuccess: () -> Unit,
    onError: (String) -> Unit
) {
    val cleanId = verificationId.trim()
    val cleanCode = otpCode.trim()
    if (cleanId.isEmpty()) {
        onError("Verification session expired. Please request a new OTP code.")
        return
    }
    scope.launch {
        try {
            val credential = PhoneAuthProvider.getCredential(cleanId, cleanCode)
            val result = withTimeoutOrNull(25_000L) {
                Firebase.auth.signInWithCredential(credential).await()
            }
            if (result == null) {
                AuthDiagnostics.recordEvent("Phone OTP verify timed out")
                onError("Verification timed out. Please check your internet connection and retry.")
            } else if (result.user != null) {
                AuthDiagnostics.recordEvent("Phone OTP sign-in succeeded")
                onSuccess()
            } else {
                onError("Unable to complete sign-in. Please request a new OTP code.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val code = (e as? FirebaseAuthException)?.errorCode
            AuthDiagnostics.recordEvent("Phone OTP verify failed (${code ?: e.javaClass.simpleName})")
            onError(AuthErrorMapper.mapErrorMessage(code, e.localizedMessage))
        }
    }
}
