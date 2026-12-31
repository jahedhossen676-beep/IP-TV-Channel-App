package com.example.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.preferences.AppUpdateHistoryEntry
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueGlow
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LivePulseRed
import com.example.ui.theme.NavySurfaceElevated
import com.example.data.model.LiveSyncSignal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.tasks.await
import java.io.File
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

data class AppUpdateInfo(
    val latestVersionCode: Int = 0,
    val latestVersionName: String = "",
    val updateTitle: String = "Update Available",
    val releaseNotes: String = "",
    val updateUrl: String = "",
    val forceUpdate: Boolean = false,
    val sha256: String = "",
    val fileSize: Long = 0L,
    val minSupportedVersion: Int = 0,
    val publishedAt: Long = 0L
)

object AppUpdatePolicy {
    const val MAX_URL_LENGTH = 2048
    const val MAX_REDIRECT_URL_LENGTH = 4096
    const val MAX_TITLE_LENGTH = 120
    const val MAX_VERSION_NAME_LENGTH = 40
    const val MAX_RELEASE_NOTES_LENGTH = 1000

    sealed class RedirectResolution {
        data class Allowed(val url: String) : RedirectResolution()
        data class Blocked(val reason: String) : RedirectResolution()
    }

    private val IPV4_REGEX = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")
    private val GITHUB_RELEASE_HTML_REGEX = Regex(
        "^https://(www\\.)?github\\.com/[^/]+/[^/]+/releases(/tag/[^?#]+|/latest)?/?([?#].*)?$",
        RegexOption.IGNORE_CASE
    )

    fun isGitHubHost(host: String): Boolean {
        val h = host.trim().lowercase().removeSuffix(".")
        return h == "github.com" ||
            h.endsWith(".github.com") ||
            h == "githubusercontent.com" ||
            h.endsWith(".githubusercontent.com")
    }

    fun isGitHubReleaseHtmlPageUrl(raw: String): Boolean =
        GITHUB_RELEASE_HTML_REGEX.matches(raw.trim())

    fun isBlockedOrPrivateHost(rawHost: String): Boolean {
        val host = rawHost.trim().lowercase().removePrefix("[").removeSuffix("]").removeSuffix(".")
        if (host.isEmpty()) return true
        if (host == "localhost" ||
            host.endsWith(".localhost") ||
            host.endsWith(".local") ||
            host == "metadata.google.internal" ||
            host == "0.0.0.0" ||
            host == "::1" ||
            (host.contains(':') && (host.startsWith("fe80:") || host.startsWith("fc") || host.startsWith("fd")))
        ) {
            return true
        }
        val ipv4 = IPV4_REGEX.matchEntire(host)
        if (ipv4 != null) {
            val o1 = ipv4.groupValues[1].toIntOrNull() ?: return true
            val o2 = ipv4.groupValues[2].toIntOrNull() ?: return true
            val o3 = ipv4.groupValues[3].toIntOrNull() ?: return true
            val o4 = ipv4.groupValues[4].toIntOrNull() ?: return true
            if (o1 !in 0..255 || o2 !in 0..255 || o3 !in 0..255 || o4 !in 0..255) return true
            if (o1 == 0 || o1 == 10 || o1 == 127) return true
            if (o1 == 169 && o2 == 254) return true
            if (o1 == 172 && o2 in 16..31) return true
            if (o1 == 192 && o2 == 168) return true
            if (o1 == 100 && o2 in 64..127) return true
        }
        return false
    }

    private fun validateHttpsUrlInternal(raw: String, maxLength: Int): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > maxLength) return false
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        if (trimmed.any { it.isWhitespace() || it.code < 0x20 || it.code == 0x7F }) return false
        return runCatching {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase()
            val host = uri.host?.trim().orEmpty()
            val userInfo = uri.rawUserInfo
            val validPort = uri.port == -1 || uri.port == 443
            scheme == "https" &&
                userInfo.isNullOrEmpty() &&
                validPort &&
                host.isNotEmpty() &&
                host.contains('.') &&
                !host.startsWith('.') &&
                !host.endsWith('.') &&
                !isBlockedOrPrivateHost(host)
        }.getOrDefault(false)
    }

    fun isSafeUpdateUrl(raw: String): Boolean =
        validateHttpsUrlInternal(raw, MAX_URL_LENGTH)

    fun isSafeRedirectUrl(raw: String): Boolean =
        validateHttpsUrlInternal(raw, MAX_REDIRECT_URL_LENGTH)

    /**
     * Resolves HTTP 3xx redirect Location headers (including relative paths and long pre-signed
     * GitHub Releases CDN/S3/Azure URLs) while strictly blocking HTTP downgrades, control chars,
     * embedded credentials, non-HTTPS schemes, and private/loopback/metadata hosts.
     */
    fun resolveAndValidateRedirectUrl(baseUrl: String, locationHeader: String): RedirectResolution {
        val rawLocation = locationHeader.trim()
        if (rawLocation.isEmpty()) {
            return RedirectResolution.Blocked("Empty redirect Location header.")
        }
        if (rawLocation.any { it.code < 0x20 || it.code == 0x7F }) {
            return RedirectResolution.Blocked("Blocked unsafe redirect header characters.")
        }
        if (rawLocation.startsWith("http://", ignoreCase = true)) {
            val host = runCatching { URL(rawLocation).host }.getOrDefault("").ifBlank { "unknown" }
            return RedirectResolution.Blocked(
                "Blocked insecure HTTP or unsafe redirect during update download (http://$host)."
            )
        }
        // Real CDNs occasionally leave literal spaces in query/filename parameters; encode only spaces
        val normalizedLocation = rawLocation.replace(" ", "%20")
        val resolved = runCatching {
            val base = URI(baseUrl.trim())
            base.resolve(normalizedLocation).toASCIIString()
        }.getOrElse {
            runCatching { URL(URL(baseUrl.trim()), normalizedLocation).toExternalForm() }.getOrDefault("")
        }
        if (resolved.isEmpty()) {
            return RedirectResolution.Blocked("Invalid redirect URL received from server.")
        }
        if (!resolved.startsWith("https://", ignoreCase = true)) {
            val scheme = resolved.substringBefore(":", missingDelimiterValue = "unknown")
            return RedirectResolution.Blocked(
                "Blocked insecure HTTP or unsafe redirect during update download (scheme: $scheme)."
            )
        }
        if (resolved.length > MAX_REDIRECT_URL_LENGTH) {
            return RedirectResolution.Blocked(
                "Blocked unsafe redirect exceeding safe length limit (${resolved.length} chars)."
            )
        }
        if (isSafeRedirectUrl(resolved)) {
            return RedirectResolution.Allowed(resolved)
        }
        // Pinpoint the exact reason using java.net.URL for actionable error diagnostics
        val parsed = runCatching { URL(resolved) }.getOrNull()
            ?: return RedirectResolution.Blocked("Blocked insecure HTTP or unsafe redirect during update download (malformed URL).")
        if (!parsed.userInfo.isNullOrEmpty()) {
            return RedirectResolution.Blocked("Blocked unsafe redirect containing embedded credentials.")
        }
        if (parsed.port != -1 && parsed.port != 443) {
            return RedirectResolution.Blocked("Blocked unsafe redirect to non-standard port (${parsed.port}).")
        }
        val host = parsed.host.orEmpty().trim()
        if (host.isEmpty() || !host.contains('.') || host.startsWith('.') || host.endsWith('.')) {
            return RedirectResolution.Blocked("Blocked unsafe redirect to invalid host ($host).")
        }
        if (isBlockedOrPrivateHost(host)) {
            return RedirectResolution.Blocked("Blocked unsafe redirect to private or local host ($host).")
        }
        if (resolved.any { it.isWhitespace() || it.code < 0x20 || it.code == 0x7F }) {
            return RedirectResolution.Blocked("Blocked unsafe redirect containing invalid whitespace or control characters.")
        }
        return RedirectResolution.Blocked("Blocked insecure HTTP or unsafe redirect during update download ($host).")
    }

    fun isUpdateAvailable(currentVersionCode: Int, info: AppUpdateInfo): Boolean {
        return info.latestVersionCode > currentVersionCode &&
            info.latestVersionName.isNotBlank() &&
            isSafeUpdateUrl(info.updateUrl)
    }

    fun isForceUpdateRequired(currentVersionCode: Int, info: AppUpdateInfo): Boolean {
        return info.forceUpdate || (info.minSupportedVersion > currentVersionCode)
    }

    fun validateForPublish(info: AppUpdateInfo): String? {
        if (info.latestVersionCode < 1) {
            return "Version code must be 1 or higher (example: 2)."
        }
        val versionName = info.latestVersionName.trim()
        if (versionName.isEmpty() || versionName.length > MAX_VERSION_NAME_LENGTH) {
            return "Enter a valid version name (example: 1.1)."
        }
        val title = info.updateTitle.trim()
        if (title.isEmpty() || title.length > MAX_TITLE_LENGTH) {
            return "Enter a short update title (1–$MAX_TITLE_LENGTH chars)."
        }
        if (info.releaseNotes.trim().length > MAX_RELEASE_NOTES_LENGTH) {
            return "Release notes must be under $MAX_RELEASE_NOTES_LENGTH characters."
        }
        if (!isSafeUpdateUrl(info.updateUrl)) {
            return "Update link must be a valid HTTPS URL (e.g. https://github.com/owner/repo/releases/download/v1.2/app-debug.apk)."
        }
        if (isGitHubReleaseHtmlPageUrl(info.updateUrl)) {
            return "This is a GitHub Release web page, not an APK file. Copy the direct .apk asset link ending in /releases/download/<tag>/<file>.apk."
        }
        val sha = info.sha256.trim()
        if (sha.isNotEmpty() && !isValidSha256Hex(sha)) {
            return "SHA-256 Checksum must be exactly 64 hexadecimal characters if provided."
        }
        return null
    }

    fun isValidSha256Hex(raw: String): Boolean =
        SHA256_HEX_REGEX.matches(raw.trim())

    private val SHA256_HEX_REGEX = Regex("^[0-9a-fA-F]{64}$")

    fun verifySha256Digest(expectedHex: String, actualHex: String): Boolean {
        val exp = expectedHex.trim().lowercase()
        val act = actualHex.trim().lowercase()
        if (!isValidSha256Hex(exp) || !isValidSha256Hex(act)) return false
        return MessageDigest.isEqual(
            exp.toByteArray(Charsets.US_ASCII),
            act.toByteArray(Charsets.US_ASCII)
        )
    }

    fun isSecurityVerificationError(message: String): Boolean {
        val lower = message.lowercase()
        return lower.contains("sha-256") ||
            lower.contains("checksum") ||
            lower.contains("integrity") ||
            lower.contains("package name mismatch") ||
            lower.contains("signing certificate") ||
            lower.contains("different key") ||
            lower.contains("lower than") ||
            lower.contains("not a valid android apk") ||
            lower.contains("insecure") ||
            lower.contains("unsafe redirect") ||
            lower.contains("blocked redirect")
    }

    /**
     * Converts internal/technical download or 4-gate verification messages into plain
     * user-friendly text so regular users never see hashes, URLs, certificate details,
     * package names, or HTTP diagnostics.
     */
    fun sanitizeUserFacingError(rawError: String?): String {
        val raw = rawError?.trim().orEmpty()
        if (raw.isEmpty()) {
            return "Could not complete update. Please try again."
        }
        if (raw.contains("Install unknown apps", ignoreCase = true)) {
            return "Permission needed: Enable 'Install unknown apps' in Settings, then tap Retry."
        }
        if (raw.contains("ইন্টারনেট সংযোগ নেই")) {
            return raw
        }
        if (raw.contains("cancelled", ignoreCase = true)) {
            return "Download cancelled."
        }
        val lower = raw.lowercase()
        if (lower.contains("offline") ||
            lower.contains("network") ||
            lower.contains("timeout") ||
            lower.contains("timed out") ||
            lower.contains("unable to resolve host") ||
            lower.contains("unknownhost") ||
            lower.contains("socket") ||
            lower.contains("interrupted") ||
            lower.contains("connection")
        ) {
            return "Connection interrupted. Please check your internet and tap Retry."
        }
        if (isSecurityVerificationError(raw) ||
            lower.contains("sha") ||
            lower.contains("hash") ||
            lower.contains("signature") ||
            lower.contains("certificate") ||
            lower.contains("package") ||
            lower.contains("version code") ||
            lower.contains("github") ||
            lower.contains("http") ||
            lower.contains("https://") ||
            lower.contains("apk") ||
            lower.contains("redirect") ||
            lower.contains("html") ||
            lower.contains("server returned")
        ) {
            return "Update could not be prepared right now. Please try again later."
        }
        return raw
    }

    fun sanitizeUserFacingStatus(rawStatus: String?): String {
        val raw = rawStatus?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        val lower = raw.lowercase()
        return when {
            lower.contains("verif") ||
                lower.contains("sha") ||
                lower.contains("signature") ||
                lower.contains("certificate") ||
                lower.contains("security") ||
                lower.contains("apk") -> "Preparing update..."
            lower.contains("github") ||
                lower.contains("cloud config") ||
                lower.contains("http") -> "Checking for updates..."
            else -> raw
        }
    }

    /**
     * Returns true when the SHA-256 checksum currently in the publish form still matches the
     * previous release's checksum even though the version code, version name, or APK URL changed.
     * Prevents accidentally shipping a new APK with an old release's SHA-256 (which blocks updates).
     */
    fun shouldClearStaleSha256(
        initialInfo: AppUpdateInfo?,
        candidateVersionCode: Int,
        candidateVersionName: String,
        candidateUrl: String,
        currentSha: String
    ): Boolean {
        val prev = initialInfo ?: return false
        val prevSha = prev.sha256.trim()
        val currSha = currentSha.trim()
        if (prevSha.isEmpty() || !currSha.equals(prevSha, ignoreCase = true)) return false
        val versionChanged = candidateVersionCode != prev.latestVersionCode
        val nameChanged = candidateVersionName.trim() != prev.latestVersionName.trim()
        val urlChanged = !candidateUrl.trim().equals(prev.updateUrl.trim(), ignoreCase = true)
        return versionChanged || nameChanged || urlChanged
    }

    /**
     * Resolves the SHA-256 to publish for 1-Tap Update. Never reuses an older release's checksum
     * when bumping to a new version code or pointing to a different APK URL.
     */
    fun resolveOneTapApkSha256(
        previousInfo: AppUpdateInfo?,
        savedSha256: String,
        nextVersionCode: Int,
        targetUrl: String
    ): String {
        val prev = previousInfo ?: return ""
        val sameVersion = nextVersionCode == prev.latestVersionCode
        val sameUrl = targetUrl.trim().equals(prev.updateUrl.trim(), ignoreCase = true)
        if (!sameVersion || !sameUrl) return ""
        return prev.sha256.trim().ifBlank { savedSha256.trim() }
    }

    fun formatVersionLabel(versionName: String, versionCode: Int): String {
        val cleanName = versionName.trim().removePrefix("v").removePrefix("V").ifBlank { "1.0" }
        return "v$cleanName ($versionCode)"
    }
}

class AppUpdateRepository(private val db: FirebaseFirestore) {

    private val updateDocRef get() = db.collection(COLLECTION_APP_CONFIG).document(DOC_UPDATE)
    private val liveSyncDocRef get() = db.collection(COLLECTION_APP_CONFIG).document(DOC_LIVE_SYNC)

    private fun parseUpdateSnapshot(snapshot: DocumentSnapshot): AppUpdateInfo? {
        if (!snapshot.exists()) return null
        val code = (snapshot.getLong(FIELD_LATEST_VERSION_CODE) ?: 0L).toInt()
        val name = snapshot.getString(FIELD_LATEST_VERSION_NAME).orEmpty().trim()
        val title = snapshot.getString(FIELD_UPDATE_TITLE).orEmpty().trim()
            .ifBlank { "New Update Available" }
        val notes = snapshot.getString(FIELD_RELEASE_NOTES).orEmpty().trim()
        val url = snapshot.getString(FIELD_UPDATE_URL).orEmpty().trim()
        val force = snapshot.getBoolean(FIELD_FORCE_UPDATE) ?: false
        val sha = snapshot.getString(FIELD_SHA256).orEmpty().trim()
        val size = snapshot.getLong(FIELD_FILE_SIZE) ?: 0L
        val minSup = (snapshot.getLong(FIELD_MIN_SUPPORTED) ?: 0L).toInt()
        val pubAt = snapshot.getLong(FIELD_PUBLISHED_AT) ?: 0L

        return AppUpdateInfo(
            latestVersionCode = code,
            latestVersionName = name,
            updateTitle = title,
            releaseNotes = notes,
            updateUrl = url,
            forceUpdate = force,
            sha256 = sha,
            fileSize = size,
            minSupportedVersion = minSup,
            publishedAt = pubAt
        )
    }

    fun observeLatestUpdate(): Flow<AppUpdateInfo?> = flow {
        if (com.example.data.repository.FirestoreQuotaGuard.isPaused()) {
            emit(cachedUpdateInfo)
            return@flow
        }
        emitAll(
            updateDocRef.snapshots()
                .map { snap ->
                    com.example.data.repository.FirestoreQuotaGuard.recordReads(1, "appConfig/update")
                    parseUpdateSnapshot(snap).also { cachedUpdateInfo = it }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    if (com.example.data.repository.FirestoreQuotaGuard.isQuotaExceededError(error)) {
                        com.example.data.repository.FirestoreQuotaGuard.tripQuotaPause(
                            reason = error.message.orEmpty(),
                            operation = "listen:appConfig/update"
                        )
                    }
                    emit(cachedUpdateInfo)
                }
        )
    }

    fun observeLiveSync(): Flow<LiveSyncSignal?> = flow {
        if (com.example.data.repository.FirestoreQuotaGuard.isPaused()) {
            emit(cachedLiveSyncSignal)
            return@flow
        }
        emitAll(
            liveSyncDocRef.snapshots()
                .map { snapshot ->
                    com.example.data.repository.FirestoreQuotaGuard.recordReads(1, "appConfig/liveSync")
                    if (!snapshot.exists()) return@map null
                    LiveSyncSignal(
                        syncVersion = snapshot.getLong(FIELD_SYNC_VERSION) ?: 0L,
                        versionLabel = snapshot.getString(FIELD_VERSION_LABEL).orEmpty(),
                        message = snapshot.getString(FIELD_SYNC_MESSAGE).orEmpty(),
                        updatedBy = snapshot.getString(FIELD_UPDATED_BY).orEmpty(),
                        updatedAtMs = snapshot.getTimestamp(FIELD_UPDATED_AT)?.toDate()?.time ?: 0L
                    ).also { cachedLiveSyncSignal = it }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    if (com.example.data.repository.FirestoreQuotaGuard.isQuotaExceededError(error)) {
                        com.example.data.repository.FirestoreQuotaGuard.tripQuotaPause(
                            reason = error.message.orEmpty(),
                            operation = "listen:appConfig/liveSync"
                        )
                    }
                    emit(cachedLiveSyncSignal)
                }
        )
    }

    suspend fun fetchLatestUpdate(): Result<AppUpdateInfo?> {
        val now = System.currentTimeMillis()
        val cached = cachedUpdateInfo
        if (cached != null && (now - cachedUpdateAtMs) < UPDATE_CACHE_TTL_MS) {
            com.example.data.repository.FirestoreQuotaGuard.recordCacheHit("appConfig/update")
            return Result.success(cached)
        }
        if (com.example.data.repository.FirestoreQuotaGuard.isPaused()) {
            return Result.success(cached)
        }
        return try {
            val snapshot = com.example.data.repository.FirestoreBackoff.withExponentialBackoff("get:appConfig/update") {
                updateDocRef.get().await()
            }
            com.example.data.repository.FirestoreQuotaGuard.recordReads(1, "get:appConfig/update")
            val parsed = parseUpdateSnapshot(snapshot)
            cachedUpdateInfo = parsed
            cachedUpdateAtMs = System.currentTimeMillis()
            Result.success(parsed)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            com.example.data.repository.handleFirestoreError(
                e,
                com.example.data.repository.OperationType.GET,
                "$COLLECTION_APP_CONFIG/$DOC_UPDATE"
            )
            Result.failure(e)
        }
    }

    suspend fun pushLiveSyncUpdate(
        versionLabel: String,
        message: String,
        updatedBy: String
    ): Result<Long> {
        if (com.example.data.repository.FirestoreQuotaGuard.isPaused()) {
            return Result.failure(com.example.data.repository.FirestoreQuotaPausedException())
        }
        return try {
            val currentSnap = runCatching { liveSyncDocRef.get().await() }.getOrNull()
            if (currentSnap != null) {
                com.example.data.repository.FirestoreQuotaGuard.recordReads(1, "get:appConfig/liveSync")
            }
            val prevVersion = currentSnap?.getLong(FIELD_SYNC_VERSION) ?: 0L
            val nextVersion = (prevVersion + 1L).coerceAtLeast(1L)
            val payload = hashMapOf<String, Any>(
                FIELD_SYNC_VERSION to nextVersion,
                FIELD_VERSION_LABEL to versionLabel.trim().take(40),
                FIELD_SYNC_MESSAGE to message.trim().take(300),
                FIELD_UPDATED_BY to updatedBy.trim().take(160),
                FIELD_UPDATED_AT to FieldValue.serverTimestamp()
            )
            liveSyncDocRef.set(payload).await()
            Result.success(nextVersion)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            com.example.data.repository.handleFirestoreError(
                e,
                com.example.data.repository.OperationType.WRITE,
                "$COLLECTION_APP_CONFIG/$DOC_LIVE_SYNC"
            )
            Result.failure(e)
        }
    }

    suspend fun publishUpdate(info: AppUpdateInfo): Result<Unit> {
        if (com.example.data.repository.FirestoreQuotaGuard.isPaused()) {
            return Result.failure(com.example.data.repository.FirestoreQuotaPausedException())
        }
        val cleaned = info.copy(
            latestVersionName = info.latestVersionName.trim(),
            updateTitle = info.updateTitle.trim(),
            releaseNotes = info.releaseNotes.trim(),
            updateUrl = info.updateUrl.trim(),
            sha256 = info.sha256.trim().lowercase()
        )
        val validationError = AppUpdatePolicy.validateForPublish(cleaned)
        if (validationError != null) {
            return Result.failure(IllegalArgumentException(validationError))
        }
        return try {
            val payload = hashMapOf<String, Any>(
                FIELD_LATEST_VERSION_CODE to cleaned.latestVersionCode,
                FIELD_LATEST_VERSION_NAME to cleaned.latestVersionName,
                FIELD_UPDATE_TITLE to cleaned.updateTitle,
                FIELD_RELEASE_NOTES to cleaned.releaseNotes,
                FIELD_UPDATE_URL to cleaned.updateUrl,
                FIELD_FORCE_UPDATE to cleaned.forceUpdate,
                FIELD_SHA256 to cleaned.sha256,
                FIELD_FILE_SIZE to cleaned.fileSize,
                FIELD_MIN_SUPPORTED to cleaned.minSupportedVersion,
                FIELD_PUBLISHED_AT to System.currentTimeMillis(),
                FIELD_UPDATED_AT to FieldValue.serverTimestamp()
            )
            updateDocRef.set(payload).await()
            cachedUpdateInfo = cleaned
            cachedUpdateAtMs = System.currentTimeMillis()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            com.example.data.repository.handleFirestoreError(
                e,
                com.example.data.repository.OperationType.WRITE,
                "$COLLECTION_APP_CONFIG/$DOC_UPDATE"
            )
            Result.failure(e)
        }
    }

    @Volatile
    private var cachedUpdateInfo: AppUpdateInfo? = null
    @Volatile
    private var cachedUpdateAtMs: Long = 0L
    @Volatile
    private var cachedLiveSyncSignal: LiveSyncSignal? = null
    private val UPDATE_CACHE_TTL_MS = 15L * 60L * 1000L

    companion object {
        const val COLLECTION_APP_CONFIG = "appConfig"
        const val DOC_UPDATE = "update"
        const val DOC_LIVE_SYNC = "liveSync"

        private const val FIELD_LATEST_VERSION_CODE = "latestVersionCode"
        private const val FIELD_LATEST_VERSION_NAME = "latestVersionName"
        private const val FIELD_UPDATE_TITLE = "updateTitle"
        private const val FIELD_RELEASE_NOTES = "releaseNotes"
        private const val FIELD_UPDATE_URL = "updateUrl"
        private const val FIELD_FORCE_UPDATE = "forceUpdate"
        private const val FIELD_SHA256 = "sha256"
        private const val FIELD_FILE_SIZE = "fileSize"
        private const val FIELD_MIN_SUPPORTED = "minSupportedVersion"
        private const val FIELD_PUBLISHED_AT = "publishedAt"
        private const val FIELD_UPDATED_AT = "updatedAt"
        private const val FIELD_SYNC_VERSION = "syncVersion"
        private const val FIELD_VERSION_LABEL = "versionLabel"
        private const val FIELD_SYNC_MESSAGE = "message"
        private const val FIELD_UPDATED_BY = "updatedBy"

        fun openUpdateUrl(context: Context, rawUrl: String): Boolean {
            if (!AppUpdatePolicy.isSafeUpdateUrl(rawUrl)) return false
            val trimmed = rawUrl.trim()
            return runCatching {
                val intent = Intent(Intent.ACTION_VIEW, trimmed.toUri()).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            }.getOrDefault(false)
        }
    }
}

object AppUpdateInstaller {

    private const val MAX_REDIRECT_HOPS = 8
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val MAX_NETWORK_RETRIES = 2
    private const val UPDATER_USER_AGENT = "IpTvChannel-Android-Updater/1.2"

    sealed class ApkVerificationResult {
        data class Verified(
            val apkFile: File,
            val sha256Hex: String,
            val versionCode: Long,
            val packageName: String
        ) : ApkVerificationResult()

        data class Failed(val reason: String) : ApkVerificationResult()
    }

    fun readyUpdatesDirectory(context: Context): File =
        File(context.applicationContext.filesDir, "app_updates").apply { mkdirs() }

    fun readyApkFileForVersion(context: Context, versionCode: Int): File =
        File(readyUpdatesDirectory(context), "verified_v${versionCode}.apk")

    fun cleanupStaleApks(context: Context, keepVersionCode: Int? = null) {
        val appCtx = context.applicationContext
        runCatching {
            File(appCtx.cacheDir, "update_download.apk").delete()
            File(appCtx.cacheDir, "update_download.apk.tmp").delete()
            readyUpdatesDirectory(appCtx).listFiles()?.forEach { file ->
                val keepName = keepVersionCode?.let { "verified_v${it}.apk" }
                if (file.isFile && file.name != keepName) {
                    file.delete()
                }
            }
        }
    }

    fun computeFileSha256(file: File): String? {
        if (!file.isFile || file.length() <= 0L) return null
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(16 * 1024)
                var read: Int
                while (input.read(buf).also { read = it } != -1) {
                    digest.update(buf, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }

    fun verifyApkFileIntegrity(
        context: Context,
        apkFile: File,
        expectedInfo: AppUpdateInfo,
        precomputedSha256: String? = null,
        requireExpectedSha256: Boolean = true
    ): ApkVerificationResult {
        if (!apkFile.isFile || apkFile.length() <= 0L) {
            return ApkVerificationResult.Failed("Downloaded APK file is empty or missing.")
        }
        if (expectedInfo.fileSize > 0L && apkFile.length() != expectedInfo.fileSize) {
            return ApkVerificationResult.Failed(
                "Downloaded APK file size mismatch (${apkFile.length()} vs expected ${expectedInfo.fileSize} bytes)."
            )
        }

        val actualSha = precomputedSha256?.trim()?.lowercase()
            ?: computeFileSha256(apkFile)
            ?: return ApkVerificationResult.Failed("Unable to compute APK SHA-256 checksum.")
        if (!AppUpdatePolicy.isValidSha256Hex(actualSha)) {
            return ApkVerificationResult.Failed("Computed invalid SHA-256 checksum.")
        }

        val expectedSha = expectedInfo.sha256.trim()
        if (expectedSha.isEmpty()) {
            if (requireExpectedSha256) {
                return ApkVerificationResult.Failed(
                    "SHA-256 Checksum missing for this release. Installation blocked for security."
                )
            }
        } else {
            if (!AppUpdatePolicy.isValidSha256Hex(expectedSha)) {
                return ApkVerificationResult.Failed("Invalid SHA-256 Checksum format configured for this update.")
            }
            if (!AppUpdatePolicy.verifySha256Digest(expectedSha, actualSha)) {
                return ApkVerificationResult.Failed(
                    "SHA-256 Checksum mismatch! Expected $expectedSha, got $actualSha. Installation blocked for security."
                )
            }
        }

        val appContext = context.applicationContext
        val pm = appContext.packageManager
        val installedPkgInfo = runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                pm.getPackageInfo(appContext.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(appContext.packageName, PackageManager.GET_SIGNATURES)
            }
        }.getOrNull() ?: return ApkVerificationResult.Failed("Cannot verify installed package signing certificate.")

        val downloadedPkgInfo = runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNATURES)
            }
        }.getOrNull() ?: return ApkVerificationResult.Failed("Downloaded file is not a valid Android APK.")

        val downloadedPkg = downloadedPkgInfo.packageName.orEmpty()
        val expectedPkg = appContext.packageName
        if (downloadedPkg != expectedPkg) {
            return ApkVerificationResult.Failed("Package name mismatch ($downloadedPkg vs $expectedPkg).")
        }

        val downloadedCode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            downloadedPkgInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            downloadedPkgInfo.versionCode.toLong()
        }
        val installedCode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            installedPkgInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            installedPkgInfo.versionCode.toLong()
        }

        if (downloadedCode < expectedInfo.latestVersionCode || downloadedCode <= installedCode) {
            return ApkVerificationResult.Failed(
                "Downloaded APK version code ($downloadedCode) is lower than required (installed: $installedCode, target: ${expectedInfo.latestVersionCode})."
            )
        }

        val instCerts = extractSignatureFingerprints(installedPkgInfo)
        val downCerts = extractSignatureFingerprints(downloadedPkgInfo)
        if (instCerts.isEmpty() || downCerts.isEmpty()) {
            return ApkVerificationResult.Failed(
                "Signing certificate could not be verified on the downloaded APK."
            )
        }
        val certMatch = instCerts.any { inst ->
            downCerts.any { down -> MessageDigest.isEqual(inst, down) }
        }
        if (!certMatch) {
            return ApkVerificationResult.Failed(
                "Signing certificate mismatch! The downloaded APK is signed with a different key."
            )
        }

        return ApkVerificationResult.Verified(
            apkFile = apkFile,
            sha256Hex = actualSha,
            versionCode = downloadedCode,
            packageName = downloadedPkg
        )
    }

    private fun extractSignatureFingerprints(pkgInfo: android.content.pm.PackageInfo): List<ByteArray> {
        val signatures = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            pkgInfo.signingInfo?.let { si ->
                if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
            }
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.signatures
        }
        if (signatures.isNullOrEmpty()) return emptyList()
        return signatures.mapNotNull { sig ->
            runCatching {
                MessageDigest.getInstance("SHA-256").digest(sig.toByteArray())
            }.getOrNull()
        }
    }

    suspend fun downloadAndVerifyApk(
        context: Context,
        info: AppUpdateInfo,
        targetFile: File = readyApkFileForVersion(context, info.latestVersionCode),
        requireExpectedSha256: Boolean = true,
        onProgress: (Float, Long, Long) -> Unit = { _, _, _ -> },
        onStatus: (String) -> Unit = {},
        onCancelHandle: ((() -> Unit)?) -> Unit = {}
    ): ApkVerificationResult = withContext(Dispatchers.IO) {
        val urlString = info.updateUrl.trim()
        if (!AppUpdatePolicy.isSafeUpdateUrl(urlString)) {
            return@withContext ApkVerificationResult.Failed("Invalid or insecure HTTPS update URL.")
        }
        if (AppUpdatePolicy.isGitHubReleaseHtmlPageUrl(urlString)) {
            return@withContext ApkVerificationResult.Failed(
                "This link opens a GitHub Release web page, not an APK file. Use the direct .apk asset URL (/releases/download/<tag>/<file>.apk)."
            )
        }

        val appContext = context.applicationContext
        targetFile.parentFile?.mkdirs()
        val stagingFile = File(targetFile.parentFile ?: appContext.cacheDir, "${targetFile.name}.tmp")
        if (stagingFile.exists()) stagingFile.delete()

        var attempt = 0
        var activeConnection: HttpsURLConnection? = null
        try {
            while (true) {
                currentCoroutineContext().ensureActive()
                if (stagingFile.exists()) stagingFile.delete()
                try {
                    var currentUrl = urlString
                    var redirectHops = 0
                    withContext(Dispatchers.Main) {
                        onStatus(if (attempt == 0) "Connecting securely..." else "Retrying download (${attempt}/$MAX_NETWORK_RETRIES)...")
                    }
                    while (true) {
                        if (!AppUpdatePolicy.isSafeRedirectUrl(currentUrl)) {
                            return@withContext ApkVerificationResult.Failed(
                                "Blocked insecure HTTP or unsafe redirect during update download."
                            )
                        }
                        val conn = (URL(currentUrl).openConnection() as? HttpsURLConnection)
                            ?: return@withContext ApkVerificationResult.Failed(
                                "Blocked insecure HTTP or unsafe redirect during update download."
                            )
                        conn.connectTimeout = CONNECT_TIMEOUT_MS
                        conn.readTimeout = READ_TIMEOUT_MS
                        conn.requestMethod = "GET"
                        conn.instanceFollowRedirects = false
                        conn.useCaches = false
                        conn.setRequestProperty("User-Agent", UPDATER_USER_AGENT)
                        conn.setRequestProperty(
                            "Accept",
                            "application/vnd.android.package-archive, application/octet-stream;q=0.9, */*;q=0.1"
                        )
                        conn.setRequestProperty("Accept-Encoding", "identity")
                        withContext(Dispatchers.Main) {
                            onCancelHandle { runCatching { conn.disconnect() } }
                        }
                        currentCoroutineContext().ensureActive()
                        conn.connect()

                        val code = conn.responseCode
                        if (code in 300..399) {
                            val location = conn.getHeaderField("Location").orEmpty().trim()
                            conn.disconnect()
                            if (redirectHops >= MAX_REDIRECT_HOPS) {
                                return@withContext ApkVerificationResult.Failed(
                                    "Too many redirects while downloading APK from update server."
                                )
                            }
                            when (val resolution = AppUpdatePolicy.resolveAndValidateRedirectUrl(currentUrl, location)) {
                                is AppUpdatePolicy.RedirectResolution.Allowed -> {
                                    currentUrl = resolution.url
                                    redirectHops++
                                    continue
                                }
                                is AppUpdatePolicy.RedirectResolution.Blocked -> {
                                    return@withContext ApkVerificationResult.Failed(resolution.reason)
                                }
                            }
                        }

                        if (code != HttpsURLConnection.HTTP_OK) {
                            conn.disconnect()
                            val hint = when (code) {
                                404 -> " (Check that the GitHub Release asset link exists and is public.)"
                                403 -> " (Server denied access; verify the release is public and direct.)"
                                else -> ""
                            }
                            if (code in 500..599 && attempt < MAX_NETWORK_RETRIES) {
                                attempt++
                                kotlinx.coroutines.delay(attempt * 2_000L)
                                break
                            }
                            return@withContext ApkVerificationResult.Failed(
                                "Server returned HTTP $code while downloading APK.$hint"
                            )
                        }

                        val contentType = conn.contentType.orEmpty().lowercase()
                        if (contentType.contains("text/html") || contentType.contains("application/xhtml")) {
                            conn.disconnect()
                            return@withContext ApkVerificationResult.Failed(
                                "Update URL returned a web page (HTML) instead of an APK file. Use the direct GitHub Releases .apk asset link."
                            )
                        }
                        activeConnection = conn
                        break
                    }

                    val connection = activeConnection ?: continue
                    val serverContentLength = connection.contentLengthLong
                    val totalBytes = when {
                        serverContentLength > 0L -> serverContentLength
                        info.fileSize > 0L -> info.fileSize
                        else -> -1L
                    }
                    var downloadedBytes = 0L
                    var lastProgressEmitMs = 0L
                    val digest = MessageDigest.getInstance("SHA-256")

                    withContext(Dispatchers.Main) { onStatus("Downloading Update...") }
                    connection.inputStream.use { input ->
                        stagingFile.outputStream().use { output ->
                            val buffer = ByteArray(16 * 1024)
                            var bytesRead: Int
                            while (input.read(buffer).also { bytesRead = it } != -1) {
                                currentCoroutineContext().ensureActive()
                                output.write(buffer, 0, bytesRead)
                                digest.update(buffer, 0, bytesRead)
                                downloadedBytes += bytesRead
                                val nowMs = System.currentTimeMillis()
                                if (nowMs - lastProgressEmitMs >= 120L || (totalBytes > 0L && downloadedBytes >= totalBytes)) {
                                    lastProgressEmitMs = nowMs
                                    val progress = if (totalBytes > 0L) {
                                        (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                    } else {
                                        -1f
                                    }
                                    val snapBytes = downloadedBytes
                                    withContext(Dispatchers.Main) {
                                        onProgress(progress, snapBytes, totalBytes)
                                    }
                                }
                            }
                        }
                    }
                    runCatching { connection.disconnect() }
                    activeConnection = null
                    withContext(Dispatchers.Main) { onCancelHandle(null) }

                    val computedHash = digest.digest().joinToString("") { "%02x".format(it) }
                    withContext(Dispatchers.Main) { onStatus("Verifying SHA-256 & APK signature...") }

                    val verification = verifyApkFileIntegrity(
                        context = appContext,
                        apkFile = stagingFile,
                        expectedInfo = info,
                        precomputedSha256 = computedHash,
                        requireExpectedSha256 = requireExpectedSha256
                    )
                    return@withContext when (verification) {
                        is ApkVerificationResult.Failed -> {
                            stagingFile.delete()
                            verification
                        }
                        is ApkVerificationResult.Verified -> {
                            if (targetFile.exists()) targetFile.delete()
                            if (!stagingFile.renameTo(targetFile)) {
                                stagingFile.copyTo(targetFile, overwrite = true)
                                stagingFile.delete()
                            }
                            verification.copy(apkFile = targetFile)
                        }
                    }
                } catch (ce: CancellationException) {
                    stagingFile.delete()
                    throw ce
                } catch (ioe: java.io.IOException) {
                    runCatching { activeConnection?.disconnect() }
                    activeConnection = null
                    stagingFile.delete()
                    if (attempt < MAX_NETWORK_RETRIES) {
                        attempt++
                        kotlinx.coroutines.delay(attempt * 2_000L)
                        continue
                    }
                    return@withContext ApkVerificationResult.Failed(
                        "Network interrupted while downloading update: ${ioe.localizedMessage ?: ioe.javaClass.simpleName}"
                    )
                }
            }
        } catch (ce: CancellationException) {
            stagingFile.delete()
            throw ce
        } catch (e: Exception) {
            stagingFile.delete()
            return@withContext ApkVerificationResult.Failed(
                "Download or verification failed: ${e.localizedMessage ?: e.javaClass.simpleName}"
            )
        } finally {
            runCatching { activeConnection?.disconnect() }
            withContext(NonCancellable + Dispatchers.Main) {
                onCancelHandle(null)
            }
        }
        @Suppress("UNREACHABLE_CODE")
        ApkVerificationResult.Failed("Unexpected download failure.")
    }

    suspend fun downloadAndInstallApk(
        context: Context,
        info: AppUpdateInfo,
        onProgress: (Float, Long, Long) -> Unit,
        onError: (String) -> Unit,
        onSuccess: () -> Unit,
        onStatus: (String) -> Unit = {},
        onCancelHandle: ((() -> Unit)?) -> Unit = {}
    ) {
        val targetFile = readyApkFileForVersion(context, info.latestVersionCode)
        val cachedCheck = if (targetFile.isFile) {
            withContext(Dispatchers.IO) {
                verifyApkFileIntegrity(
                    context = context,
                    apkFile = targetFile,
                    expectedInfo = info,
                    requireExpectedSha256 = true
                )
            }
        } else null

        val verified = if (cachedCheck is ApkVerificationResult.Verified) {
            cachedCheck
        } else {
            when (
                val dl = downloadAndVerifyApk(
                    context = context,
                    info = info,
                    targetFile = targetFile,
                    requireExpectedSha256 = true,
                    onProgress = onProgress,
                    onStatus = onStatus,
                    onCancelHandle = onCancelHandle
                )
            ) {
                is ApkVerificationResult.Verified -> dl
                is ApkVerificationResult.Failed -> {
                    withContext(Dispatchers.Main) { onError(dl.reason) }
                    return
                }
            }
        }

        val appContext = context.applicationContext
        if (!canInstallPackages(appContext)) {
            withContext(Dispatchers.Main) {
                onError("Permission needed: Enable 'Install unknown apps' for IP TV Channel in Settings, then tap Retry.")
            }
            return
        }

        withContext(Dispatchers.Main) {
            onStatus("Opening Android installer...")
            val installed = launchVerifiedInstaller(appContext, verified.apkFile, info)
            if (installed) {
                onSuccess()
            } else {
                onError("Failed to launch Android Package Installer.")
            }
        }
    }

    fun launchVerifiedInstaller(
        context: Context,
        apkFile: File,
        expectedInfo: AppUpdateInfo
    ): Boolean {
        val check = verifyApkFileIntegrity(
            context = context,
            apkFile = apkFile,
            expectedInfo = expectedInfo,
            requireExpectedSha256 = true
        )
        if (check !is ApkVerificationResult.Verified) {
            return false
        }
        return triggerInstallIntent(context, check.apkFile)
    }

    fun openPackageInstallerForVerifiedApk(
        context: Context,
        verified: ApkVerificationResult.Verified
    ): Boolean = triggerInstallIntent(context.applicationContext, verified.apkFile)

    fun canInstallPackages(context: Context): Boolean {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            runCatching { context.applicationContext.packageManager.canRequestPackageInstalls() }
                .getOrDefault(true)
        } else {
            true
        }
    }

    fun openUnknownSourcesSettings(context: Context): Boolean {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) return false
        return runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                "package:${context.packageName}".toUri()
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun triggerInstallIntent(context: Context, apkFile: File): Boolean {
        return runCatching {
            val authority = "${context.packageName}.fileprovider"
            val apkUri: Uri = FileProvider.getUriForFile(context, authority, apkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}

@Composable
fun AppUpdateDialog(
    info: AppUpdateInfo,
    currentVersionName: String,
    currentVersionCode: Int,
    onUpdateNow: () -> Unit,
    onDismiss: () -> Unit,
    isChecking: Boolean = false,
    isDownloading: Boolean = false,
    isReadyToInstall: Boolean = false,
    downloadProgress: Float = 0f,
    downloadBytesText: String = "",
    downloadStatusText: String = "Downloading Update...",
    downloadError: String? = null,
    updateHistory: List<AppUpdateHistoryEntry> = emptyList(),
    onCancelDownload: () -> Unit = {},
    onOpenInstallSettings: (() -> Unit)? = null,
    onOpenInBrowser: (() -> Unit)? = null
) {
    @Suppress("UNUSED_PARAMETER")
    val unusedBrowserCallback = onOpenInBrowser

    val isForced = AppUpdatePolicy.isForceUpdateRequired(currentVersionCode, info)
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val accentBlue = if (isDark) ElectricBlueBright else ElectricBlue
    val emeraldSuccess = if (isDark) EmeraldOnline else Color(0xFF0E8A5F)
    val errorColor = MaterialTheme.colorScheme.error

    val isAnimatingActivity = isChecking || isDownloading
    val pulseTransition = rememberInfiniteTransition(label = "update_icon_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.09f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "update_pulse_scale"
    )

    val statusBadgeText = when {
        downloadError != null -> "Paused"
        isDownloading -> "Downloading"
        isChecking -> "Checking"
        isReadyToInstall -> "Update Ready"
        else -> "Update Available"
    }
    val statusBadgeColor = when {
        downloadError != null -> errorColor
        isReadyToInstall -> emeraldSuccess
        else -> accentBlue
    }
    val heroGradient = Brush.linearGradient(
        colors = if (isDark) {
            listOf(
                ElectricBlueGlow.copy(alpha = 0.44f),
                NavySurfaceElevated
            )
        } else {
            listOf(
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                MaterialTheme.colorScheme.surfaceContainerHigh
            )
        }
    )

    AlertDialog(
        onDismissRequest = {
            if (!isForced && !isDownloading) onDismiss()
        },
        properties = DialogProperties(
            dismissOnBackPress = !isForced && !isDownloading,
            dismissOnClickOutside = !isForced && !isDownloading
        ),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Surface(
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, statusBadgeColor.copy(alpha = 0.35f)),
                color = Color.Transparent,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(heroGradient)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .graphicsLayer {
                                val scale = if (isAnimatingActivity) pulseScale else 1f
                                scaleX = scale
                                scaleY = scale
                            }
                            .clip(RoundedCornerShape(13.dp))
                            .background(statusBadgeColor.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                downloadError != null -> Icons.Filled.ErrorOutline
                                isReadyToInstall -> Icons.Filled.CheckCircle
                                else -> Icons.Filled.SystemUpdate
                            },
                            contentDescription = "App update available",
                            tint = statusBadgeColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "IP TV Channel",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = accentBlue
                        )
                        Text(
                            text = info.updateTitle.ifBlank { "Update Available" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = statusBadgeColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, statusBadgeColor.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = statusBadgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = statusBadgeColor,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, accentBlue.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Current Version",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = AppUpdatePolicy.formatVersionLabel(currentVersionName, currentVersionCode),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = accentBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "New Version",
                                style = MaterialTheme.typography.labelSmall,
                                color = emeraldSuccess
                            )
                            Text(
                                text = AppUpdatePolicy.formatVersionLabel(info.latestVersionName, info.latestVersionCode),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = emeraldSuccess
                            )
                        }
                    }
                }

                if (isReadyToInstall && !isDownloading && downloadError == null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = emeraldSuccess.copy(alpha = 0.13f),
                        border = BorderStroke(1.dp, emeraldSuccess.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("app_update_ready_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Update ready",
                                tint = emeraldSuccess,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Update Ready to Install",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = emeraldSuccess
                                )
                                Text(
                                    text = "Download complete. Tap Install Update to upgrade seamlessly.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                if (isChecking && !isDownloading) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, accentBlue.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Checking for the latest version…",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = accentBlue
                            )
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50)),
                                color = accentBlue,
                                trackColor = accentBlue.copy(alpha = 0.16f),
                                strokeCap = StrokeCap.Round
                            )
                        }
                    }
                }

                if (isDownloading) {
                    val userStatusText = AppUpdatePolicy.sanitizeUserFacingStatus(downloadStatusText)
                        .ifBlank { "Downloading Update..." }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, accentBlue.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = userStatusText,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = accentBlue
                                )
                                Text(
                                    text = if (downloadProgress >= 0f) {
                                        "${(downloadProgress.coerceIn(0f, 1f) * 100f).toInt()}%"
                                    } else {
                                        "..."
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = emeraldSuccess
                                )
                            }
                            if (downloadProgress >= 0f) {
                                val animatedProgress by animateFloatAsState(
                                    targetValue = downloadProgress.coerceIn(0f, 1f),
                                    animationSpec = tween(durationMillis = 220),
                                    label = "update_download_progress"
                                )
                                LinearProgressIndicator(
                                    progress = { animatedProgress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(50))
                                        .testTag("app_update_progress_bar"),
                                    color = emeraldSuccess,
                                    trackColor = accentBlue.copy(alpha = 0.18f),
                                    strokeCap = StrokeCap.Round
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(50))
                                        .testTag("app_update_progress_bar"),
                                    color = emeraldSuccess,
                                    trackColor = accentBlue.copy(alpha = 0.18f),
                                    strokeCap = StrokeCap.Round
                                )
                            }
                            if (downloadBytesText.isNotBlank()) {
                                Text(
                                    text = downloadBytesText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                val categorizedNotes = remember(info.releaseNotes) {
                    GitHubReleaseUpdateChecker.parseCategorizedReleaseNotes(info.releaseNotes)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("app_update_whats_new_section"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "What's New",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = accentBlue
                    )
                    if (categorizedNotes.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No release notes provided for this version.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        categorizedNotes.forEach { section ->
                            val (catIcon, catTint) = releaseCategoryVisuals(
                                category = section.category,
                                accentBlue = accentBlue,
                                emeraldSuccess = emeraldSuccess
                            )
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, catTint.copy(alpha = 0.25f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = catIcon,
                                            contentDescription = null,
                                            tint = catTint,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = section.category.title,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = catTint
                                        )
                                    }
                                    section.items.forEach { noteItem ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .padding(top = 7.dp)
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(catTint)
                                            )
                                            Text(
                                                text = noteItem,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (updateHistory.isNotEmpty()) {
                    UpdateHistoryListCard(
                        history = updateHistory,
                        modifier = Modifier.testTag("app_update_history_card")
                    )
                }

                downloadError?.let { rawErr ->
                    val userErr = AppUpdatePolicy.sanitizeUserFacingError(rawErr)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = errorColor.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, errorColor.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = errorColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = userErr,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = errorColor
                                )
                            }
                            if (userErr.contains("Install unknown apps", ignoreCase = true) &&
                                onOpenInstallSettings != null
                            ) {
                                OutlinedButton(
                                    onClick = onOpenInstallSettings,
                                    modifier = Modifier.testTag("app_update_install_settings_button")
                                ) {
                                    Text("Open Install Settings")
                                }
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = emeraldSuccess.copy(alpha = 0.11f),
                    border = BorderStroke(1.dp, emeraldSuccess.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "অ্যাপ আনইনস্টল করতে হবে না। আপনার ফেভারিট চ্যানেল, হিস্টোরি এবং লগইন নিরাপদ থাকবে।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(11.dp)
                    )
                }

                if (isForced) {
                    Text(
                        text = "Required update to keep streaming smoothly.",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = errorColor
                    )
                }
            }
        },
        confirmButton = {
            if (isDownloading) {
                OutlinedButton(
                    onClick = onCancelDownload,
                    modifier = Modifier.testTag("app_update_cancel_download_button")
                ) {
                    Text("Cancel")
                }
            } else {
                val buttonColor = if (isReadyToInstall && downloadError == null) {
                    emeraldSuccess
                } else {
                    ElectricBlue
                }
                val actionIcon = when {
                    downloadError != null -> Icons.Filled.Refresh
                    isReadyToInstall -> Icons.Filled.CheckCircle
                    else -> Icons.Filled.Download
                }
                val actionLabel = when {
                    downloadError != null -> "Retry"
                    isReadyToInstall -> "Install Update"
                    else -> "Update Now"
                }
                Button(
                    onClick = onUpdateNow,
                    colors = ButtonDefaults.buttonColors(containerColor = buttonColor),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("app_update_now_button")
                ) {
                    Icon(
                        imageVector = actionIcon,
                        contentDescription = null,
                        tint = CrispWhite,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(actionLabel, color = CrispWhite, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        dismissButton = if (!isForced && !isDownloading) {
            {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("app_update_later_button")
                ) {
                    Text("Later")
                }
            }
        } else {
            null
        }
    )
}

private fun releaseCategoryVisuals(
    category: ReleaseNoteCategory,
    accentBlue: Color,
    emeraldSuccess: Color
): Pair<ImageVector, Color> = when (category) {
    ReleaseNoteCategory.NEW_FEATURES -> Icons.Filled.AutoAwesome to accentBlue
    ReleaseNoteCategory.PERFORMANCE -> Icons.Filled.RocketLaunch to emeraldSuccess
    ReleaseNoteCategory.BUG_FIXES -> Icons.Filled.CheckCircle to accentBlue
    ReleaseNoteCategory.SECURITY -> Icons.Filled.VerifiedUser to emeraldSuccess
    ReleaseNoteCategory.HIGHLIGHTS -> Icons.Filled.AutoAwesome to accentBlue
}

internal fun formatUpdateHistoryDate(timestampMs: Long): String {
    if (timestampMs <= 0L) return "Recent"
    return runCatching {
        SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(timestampMs))
    }.getOrDefault("Recent")
}

@Composable
fun UpdateHistoryListCard(
    history: List<AppUpdateHistoryEntry>,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val accentBlue = if (isDark) ElectricBlueBright else ElectricBlue
    val emeraldSuccess = if (isDark) EmeraldOnline else Color(0xFF0E8A5F)
    val errorColor = MaterialTheme.colorScheme.error
    val userSettings = com.example.ui.theme.LocalAppUserSettings.current

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.History,
                    contentDescription = null,
                    tint = accentBlue,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Update History",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (history.isEmpty()) {
                Text(
                    text = "No update history recorded yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                history.take(5).forEach { entry ->
                    val statusColor = when {
                        entry.status.equals("Installed", ignoreCase = true) -> emeraldSuccess
                        entry.status.equals("Paused", ignoreCase = true) -> errorColor
                        else -> accentBlue
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                val versionText = if (entry.previousVersionLabel.isNotBlank()) {
                                    "${entry.previousVersionLabel} → ${entry.newVersionLabel}"
                                } else {
                                    entry.newVersionLabel
                                }
                                Text(
                                    text = versionText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = com.example.settings.formatTimestampWithSettings(
                                        timestampMs = entry.updatedAtMs,
                                        settings = userSettings,
                                        includeTime = false
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = statusColor.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = entry.status,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = statusColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminPublishUpdateDialog(
    currentVersionCode: Int,
    currentVersionName: String,
    initialInfo: AppUpdateInfo?,
    isPublishing: Boolean,
    serverErrorMessage: String? = null,
    onDismiss: () -> Unit,
    onPublish: (AppUpdateInfo) -> Unit
) {
    val defaultNextCode = (initialInfo?.latestVersionCode?.takeIf { it > currentVersionCode }
        ?: (currentVersionCode + 1))
    val defaultNextName = if (initialInfo != null && defaultNextCode == initialInfo.latestVersionCode &&
        initialInfo.latestVersionName.isNotBlank()
    ) {
        initialInfo.latestVersionName
    } else {
        "1.${defaultNextCode - 1}"
    }
    val initialShaWasStale = AppUpdatePolicy.shouldClearStaleSha256(
        initialInfo = initialInfo,
        candidateVersionCode = defaultNextCode,
        candidateVersionName = defaultNextName,
        candidateUrl = initialInfo?.updateUrl.orEmpty(),
        currentSha = initialInfo?.sha256.orEmpty()
    )

    var versionCodeText by remember(initialInfo) { mutableStateOf(defaultNextCode.toString()) }
    var versionNameText by remember(initialInfo) { mutableStateOf(defaultNextName) }
    var titleText by remember(initialInfo) {
        mutableStateOf(initialInfo?.updateTitle?.ifBlank { null } ?: "New Update Available")
    }
    var notesText by remember(initialInfo) {
        mutableStateOf(
            initialInfo?.releaseNotes.orEmpty()
                .ifBlank { "Performance fixes, smoother streaming & latest live channels." }
        )
    }
    var urlText by remember(initialInfo) { mutableStateOf(initialInfo?.updateUrl.orEmpty()) }
    var shaText by remember(initialInfo) {
        mutableStateOf(if (initialShaWasStale) "" else initialInfo?.sha256.orEmpty())
    }
    var autoClearedShaNotice by remember(initialInfo) { mutableStateOf(initialShaWasStale) }
    var forceUpdate by remember(initialInfo) { mutableStateOf(initialInfo?.forceUpdate ?: false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun maybeClearStaleSha(newCode: String, newName: String, newUrl: String) {
        val parsed = newCode.toIntOrNull() ?: 0
        if (AppUpdatePolicy.shouldClearStaleSha256(initialInfo, parsed, newName, newUrl, shaText)) {
            shaText = ""
            autoClearedShaNotice = true
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isPublishing) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Filled.CloudUpload,
                contentDescription = "Publish app update",
                tint = ElectricBlueBright
            )
        },
        title = {
            Text("Publish In-App Update", style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Installed build: ${AppUpdatePolicy.formatVersionLabel(currentVersionName, currentVersionCode)}. New version code must be greater than current version code ($currentVersionCode).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = versionCodeText,
                        onValueChange = {
                            val digits = it.filter { ch -> ch.isDigit() }
                            versionCodeText = digits
                            maybeClearStaleSha(digits, versionNameText, urlText)
                            errorMessage = null
                        },
                        label = { Text("Version Code") },
                        placeholder = { Text("3") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_update_version_code_input")
                    )
                    OutlinedTextField(
                        value = versionNameText,
                        onValueChange = {
                            versionNameText = it
                            maybeClearStaleSha(versionCodeText, it, urlText)
                            errorMessage = null
                        },
                        label = { Text("Version Name") },
                        placeholder = { Text("1.2") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_update_version_name_input")
                    )
                }

                OutlinedTextField(
                    value = titleText,
                    onValueChange = {
                        titleText = it
                        errorMessage = null
                    },
                    label = { Text("Update Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = urlText,
                    onValueChange = {
                        urlText = it
                        maybeClearStaleSha(versionCodeText, versionNameText, it)
                        errorMessage = null
                    },
                    label = { Text("HTTPS APK Download Link") },
                    placeholder = { Text("https://github.com/owner/repo/releases/download/v1.2/app-debug.apk") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_update_url_input")
                )
                Text(
                    text = "Use the direct .apk asset link ending in /releases/download/<tag>/<file>.apk (not the Release web page).",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = shaText,
                    onValueChange = {
                        shaText = it
                        autoClearedShaNotice = false
                        errorMessage = null
                    },
                    label = { Text("SHA-256 Checksum (Optional)") },
                    placeholder = { Text("Leave blank or enter 64-char SHA-256 for this exact APK") },
                    singleLine = true,
                    trailingIcon = if (shaText.isNotEmpty()) {
                        {
                            TextButton(
                                onClick = {
                                    shaText = ""
                                    autoClearedShaNotice = false
                                    errorMessage = null
                                },
                                modifier = Modifier.testTag("admin_update_sha_clear_button")
                            ) {
                                Text("Clear")
                            }
                        }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_update_sha_input")
                )
                Text(
                    text = if (autoClearedShaNotice) {
                        "পুরোনো SHA-256 অটো-মুছে ফেলা হয়েছে। নতুন APK-এর SHA-256 দিন অথবা ফাঁকা রাখুন (Signature চেক চালু থাকবে)।"
                    } else {
                        "Optional: leave blank if you don't have the exact hash—HTTPS, package, version, and signing certificate checks remain active."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (autoClearedShaNotice) EmeraldOnline else MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = notesText,
                    onValueChange = {
                        notesText = it
                        errorMessage = null
                    },
                    label = { Text("Release Notes") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Force Update", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Hide 'Later' button until user updates",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = forceUpdate,
                        onCheckedChange = { forceUpdate = it }
                    )
                }

                (errorMessage ?: serverErrorMessage)?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = LivePulseRed
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isPublishing,
                onClick = {
                    val parsedCode = versionCodeText.toIntOrNull() ?: 0
                    if (parsedCode <= currentVersionCode) {
                        errorMessage = "Version code ($parsedCode) must be greater than current version code ($currentVersionCode)."
                        return@Button
                    }
                    val candidate = AppUpdateInfo(
                        latestVersionCode = parsedCode,
                        latestVersionName = versionNameText.trim(),
                        updateTitle = titleText.trim(),
                        releaseNotes = notesText.trim(),
                        updateUrl = urlText.trim(),
                        sha256 = shaText.trim(),
                        forceUpdate = forceUpdate
                    )
                    val validationError = AppUpdatePolicy.validateForPublish(candidate)
                    if (validationError != null) {
                        errorMessage = validationError
                    } else {
                        onPublish(candidate)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                modifier = Modifier.testTag("admin_update_publish_confirm_button")
            ) {
                if (isPublishing) {
                    CircularProgressIndicator(
                        color = CrispWhite,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                }
                Text("Publish Update", color = CrispWhite)
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isPublishing,
                onClick = onDismiss
            ) {
                Text("Cancel")
            }
        }
    )
}
