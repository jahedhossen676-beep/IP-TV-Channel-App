package com.example.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.SystemUpdate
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LivePulseRed
import com.example.data.model.LiveSyncSignal
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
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

    fun observeLatestUpdate(): Flow<AppUpdateInfo?> =
        updateDocRef.snapshots()
            .map { parseUpdateSnapshot(it) }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(null)
            }

    fun observeLiveSync(): Flow<LiveSyncSignal?> =
        liveSyncDocRef.snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) return@map null
                LiveSyncSignal(
                    syncVersion = snapshot.getLong(FIELD_SYNC_VERSION) ?: 0L,
                    versionLabel = snapshot.getString(FIELD_VERSION_LABEL).orEmpty(),
                    message = snapshot.getString(FIELD_SYNC_MESSAGE).orEmpty(),
                    updatedBy = snapshot.getString(FIELD_UPDATED_BY).orEmpty(),
                    updatedAtMs = snapshot.getTimestamp(FIELD_UPDATED_AT)?.toDate()?.time ?: 0L
                )
            }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(null)
            }

    suspend fun fetchLatestUpdate(): Result<AppUpdateInfo?> {
        return try {
            val snapshot = updateDocRef.get().await()
            Result.success(parseUpdateSnapshot(snapshot))
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pushLiveSyncUpdate(
        versionLabel: String,
        message: String,
        updatedBy: String
    ): Result<Long> {
        return try {
            val currentSnap = runCatching { liveSyncDocRef.get().await() }.getOrNull()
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
            Result.failure(e)
        }
    }

    suspend fun publishUpdate(info: AppUpdateInfo): Result<Unit> {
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
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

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
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000
    private const val UPDATER_USER_AGENT = "IpTvChannel-Android-Updater/1.1"

    suspend fun downloadAndInstallApk(
        context: Context,
        info: AppUpdateInfo,
        onProgress: (Float, Long, Long) -> Unit,
        onError: (String) -> Unit,
        onSuccess: () -> Unit,
        onStatus: (String) -> Unit = {}
    ) {
        withContext(Dispatchers.IO) {
            suspend fun emitError(msg: String) = withContext(Dispatchers.Main) {
                onError(msg)
            }
            suspend fun emitStatus(msg: String) = withContext(Dispatchers.Main) {
                onStatus(msg)
            }
            val urlString = info.updateUrl.trim()
            if (!AppUpdatePolicy.isSafeUpdateUrl(urlString)) {
                emitError("Invalid or insecure HTTPS update URL.")
                return@withContext
            }
            if (AppUpdatePolicy.isGitHubReleaseHtmlPageUrl(urlString)) {
                emitError("This link opens a GitHub Release web page, not an APK file. Use the direct .apk asset URL (/releases/download/<tag>/<file>.apk).")
                return@withContext
            }
            val appContext = context.applicationContext
            // Download to an isolated temp file inside app cacheDir so existing app data,
            // Room DB, Favorites, History, and Login sessions are never modified or wiped.
            val stagingFile = File(appContext.cacheDir, "update_download.apk.tmp")
            val targetFile = File(appContext.cacheDir, "update_download.apk")
            if (stagingFile.exists()) stagingFile.delete()
            if (targetFile.exists()) targetFile.delete()

            var activeConnection: HttpsURLConnection? = null
            try {
                var currentUrl = urlString
                var redirectHops = 0

                emitStatus("Connecting securely...")
                while (true) {
                    if (!AppUpdatePolicy.isSafeRedirectUrl(currentUrl)) {
                        emitError("Blocked insecure HTTP or unsafe redirect during update download.")
                        return@withContext
                    }
                    val conn = (URL(currentUrl).openConnection() as? HttpsURLConnection)
                        ?: run {
                            emitError("Blocked insecure HTTP or unsafe redirect during update download.")
                            return@withContext
                        }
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
                    // Request uncompressed bytes so Content-Length matches the real APK byte count
                    conn.setRequestProperty("Accept-Encoding", "identity")
                    conn.connect()

                    val code = conn.responseCode
                    if (code in 300..399) {
                        val location = conn.getHeaderField("Location").orEmpty().trim()
                        conn.disconnect()
                        if (redirectHops >= MAX_REDIRECT_HOPS) {
                            emitError("Too many redirects while downloading APK from update server.")
                            return@withContext
                        }
                        when (val resolution = AppUpdatePolicy.resolveAndValidateRedirectUrl(currentUrl, location)) {
                            is AppUpdatePolicy.RedirectResolution.Allowed -> {
                                currentUrl = resolution.url
                                redirectHops++
                                continue
                            }
                            is AppUpdatePolicy.RedirectResolution.Blocked -> {
                                emitError(resolution.reason)
                                return@withContext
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
                        emitError("Server returned HTTP $code while downloading APK.$hint")
                        return@withContext
                    }

                    val contentType = conn.contentType.orEmpty().lowercase()
                    if (contentType.contains("text/html") || contentType.contains("application/xhtml")) {
                        conn.disconnect()
                        emitError("Update URL returned a web page (HTML) instead of an APK file. Use the direct GitHub Releases .apk asset link.")
                        return@withContext
                    }
                    activeConnection = conn
                    break
                }

                val connection = activeConnection
                val serverContentLength = connection.contentLengthLong
                val totalBytes = when {
                    serverContentLength > 0L -> serverContentLength
                    info.fileSize > 0L -> info.fileSize
                    else -> -1L
                }
                var downloadedBytes = 0L
                var lastProgressEmitMs = 0L
                val digest = MessageDigest.getInstance("SHA-256")

                emitStatus("Downloading Update...")
                connection.inputStream.use { input ->
                    stagingFile.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var bytesRead: Int
                        while (input.read(buffer).also { bytesRead = it } != -1) {
                            output.write(buffer, 0, bytesRead)
                            digest.update(buffer, 0, bytesRead)
                            downloadedBytes += bytesRead
                            val nowMs = System.currentTimeMillis()
                            if (nowMs - lastProgressEmitMs >= 80L || (totalBytes > 0L && downloadedBytes >= totalBytes)) {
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
                connection.disconnect()
                activeConnection = null

                if (!stagingFile.exists() || stagingFile.length() <= 0L) {
                    stagingFile.delete()
                    emitError("Downloaded APK file is empty or missing.")
                    return@withContext
                }
                if (info.fileSize > 0L && stagingFile.length() != info.fileSize) {
                    val actualLen = stagingFile.length()
                    stagingFile.delete()
                    emitError("Downloaded APK file size mismatch ($actualLen vs expected ${info.fileSize} bytes).")
                    return@withContext
                }

                // Mandatory SHA-256 Checksum Verification when configured
                emitStatus("Verifying SHA-256 checksum...")
                val computedHash = digest.digest().joinToString("") { "%02x".format(it) }
                val expectedSha = info.sha256.trim()
                if (expectedSha.isNotEmpty()) {
                    if (!AppUpdatePolicy.isValidSha256Hex(expectedSha)) {
                        stagingFile.delete()
                        emitError("Invalid SHA-256 Checksum format configured for this update.")
                        return@withContext
                    }
                    if (!AppUpdatePolicy.verifySha256Digest(expectedSha, computedHash)) {
                        stagingFile.delete()
                        emitError("SHA-256 Checksum mismatch! Expected $expectedSha, got $computedHash. Installation blocked for security.")
                        return@withContext
                    }
                }

                // Verify package name, version code, and signing certificate compatibility
                emitStatus("Verifying APK integrity & signature...")
                val pm = appContext.packageManager
                val installedPkgInfo = runCatching {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        pm.getPackageInfo(appContext.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                    } else {
                        @Suppress("DEPRECATION")
                        pm.getPackageInfo(appContext.packageName, PackageManager.GET_SIGNATURES)
                    }
                }.getOrNull()

                val downloadedPkgInfo = runCatching {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        pm.getPackageArchiveInfo(stagingFile.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
                    } else {
                        @Suppress("DEPRECATION")
                        pm.getPackageArchiveInfo(stagingFile.absolutePath, PackageManager.GET_SIGNATURES)
                    }
                }.getOrNull()

                if (downloadedPkgInfo == null) {
                    stagingFile.delete()
                    emitError("Downloaded file is not a valid Android APK.")
                    return@withContext
                }

                val downloadedPkg = downloadedPkgInfo.packageName.orEmpty()
                val expectedPkg = appContext.packageName
                if (downloadedPkg != expectedPkg) {
                    stagingFile.delete()
                    emitError("Package name mismatch ($downloadedPkg vs $expectedPkg).")
                    return@withContext
                }

                val downloadedCode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                    downloadedPkgInfo.longVersionCode
                } else {
                    @Suppress("DEPRECATION")
                    downloadedPkgInfo.versionCode.toLong()
                }
                val installedCode = installedPkgInfo?.let {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        it.longVersionCode
                    } else {
                        @Suppress("DEPRECATION")
                        it.versionCode.toLong()
                    }
                } ?: 0L

                if (downloadedCode < info.latestVersionCode || downloadedCode <= installedCode) {
                    stagingFile.delete()
                    emitError("Downloaded APK version code ($downloadedCode) is lower than required (installed: $installedCode, target: ${info.latestVersionCode}).")
                    return@withContext
                }

                // Signing Certificate Compatibility Check
                if (installedPkgInfo != null) {
                    val instSigs = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        installedPkgInfo.signingInfo?.let { si ->
                            if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        installedPkgInfo.signatures
                    }
                    val downSigs = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        downloadedPkgInfo.signingInfo?.let { si ->
                            if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        downloadedPkgInfo.signatures
                    }
                    if (instSigs != null && downSigs != null) {
                        val certMatch = instSigs.any { inst -> downSigs.any { down -> inst == down } }
                        if (!certMatch) {
                            stagingFile.delete()
                            emitError("Signing certificate mismatch! The downloaded APK is signed with a different key.")
                            return@withContext
                        }
                    }
                }

                if (!stagingFile.renameTo(targetFile)) {
                    stagingFile.copyTo(targetFile, overwrite = true)
                    stagingFile.delete()
                }

                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
                    !pm.canRequestPackageInstalls()
                ) {
                    emitError("Permission needed: Enable 'Install unknown apps' for IP TV Channel in Settings, then tap Retry.")
                    return@withContext
                }

                emitStatus("Opening Android installer...")
                withContext(Dispatchers.Main) {
                    val installed = triggerInstallIntent(appContext, targetFile)
                    if (installed) {
                        onSuccess()
                    } else {
                        onError("Failed to launch Android Package Installer.")
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) {
                    stagingFile.delete()
                    throw e
                }
                stagingFile.delete()
                targetFile.delete()
                emitError("Download or verification failed: ${e.localizedMessage ?: e.javaClass.simpleName}")
            } finally {
                runCatching { activeConnection?.disconnect() }
            }
        }
    }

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
    isDownloading: Boolean = false,
    downloadProgress: Float = 0f,
    downloadBytesText: String = "",
    downloadStatusText: String = "Downloading Update...",
    downloadError: String? = null,
    onCancelDownload: () -> Unit = {},
    onOpenInstallSettings: (() -> Unit)? = null
) {
    val isForced = AppUpdatePolicy.isForceUpdateRequired(currentVersionCode, info)
    AlertDialog(
        onDismissRequest = {
            if (!isForced && !isDownloading) onDismiss()
        },
        properties = DialogProperties(
            dismissOnBackPress = !isForced && !isDownloading,
            dismissOnClickOutside = !isForced && !isDownloading
        ),
        icon = {
            Icon(
                imageVector = Icons.Filled.SystemUpdate,
                contentDescription = "App update available",
                tint = ElectricBlueBright,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = info.updateTitle.ifBlank { "Update Available" },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ElectricBlue.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = AppUpdatePolicy.formatVersionLabel(currentVersionName, currentVersionCode),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = ElectricBlueBright,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = AppUpdatePolicy.formatVersionLabel(info.latestVersionName, info.latestVersionCode),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldOnline
                        )
                    }
                }

                if (info.releaseNotes.isNotBlank()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "What's New",
                            style = MaterialTheme.typography.labelLarge,
                            color = ElectricBlueBright
                        )
                        Text(
                            text = info.releaseNotes,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (isDownloading) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = downloadStatusText.ifBlank { "Downloading Update..." },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = ElectricBlueBright
                            )
                            Text(
                                text = if (downloadProgress >= 0f) {
                                    "${(downloadProgress.coerceIn(0f, 1f) * 100f).toInt()}%"
                                } else {
                                    "..."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldOnline
                            )
                        }
                        if (downloadProgress >= 0f) {
                            LinearProgressIndicator(
                                progress = { downloadProgress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("app_update_progress_bar"),
                                color = EmeraldOnline,
                                trackColor = ElectricBlue.copy(alpha = 0.2f)
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("app_update_progress_bar"),
                                color = EmeraldOnline,
                                trackColor = ElectricBlue.copy(alpha = 0.2f)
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

                downloadError?.let { err ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = LivePulseRed.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, LivePulseRed.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = LivePulseRed
                            )
                            if (err.contains("Install unknown apps", ignoreCase = true) &&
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
                    shape = RoundedCornerShape(10.dp),
                    color = EmeraldOnline.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, EmeraldOnline.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "অ্যাপ আনইনস্টল করতে হবে না। আপনার ফেভারিট চ্যানেল, হিস্টোরি এবং লগইন নিরাপদ থাকবে।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                if (isForced) {
                    Text(
                        text = "Required update to keep streaming smoothly.",
                        style = MaterialTheme.typography.labelSmall,
                        color = LivePulseRed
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
                Button(
                    onClick = onUpdateNow,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                    modifier = Modifier.testTag("app_update_now_button")
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(if (downloadError != null) "Retry" else "Update Now", color = CrispWhite)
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
    val defaultNextName = initialInfo?.latestVersionName?.takeIf { it.isNotBlank() }
        ?: "1.${currentVersionCode}"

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
    var shaText by remember(initialInfo) { mutableStateOf(initialInfo?.sha256.orEmpty()) }
    var forceUpdate by remember(initialInfo) { mutableStateOf(initialInfo?.forceUpdate ?: false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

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
                            versionCodeText = it.filter { ch -> ch.isDigit() }
                            errorMessage = null
                        },
                        label = { Text("Version Code") },
                        placeholder = { Text("2") },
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
                            errorMessage = null
                        },
                        label = { Text("Version Name") },
                        placeholder = { Text("1.1") },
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
                        errorMessage = null
                    },
                    label = { Text("SHA-256 Checksum (Recommended)") },
                    placeholder = { Text("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_update_sha_input")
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
