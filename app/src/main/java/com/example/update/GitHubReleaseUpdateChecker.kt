package com.example.update

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import javax.net.ssl.HttpsURLConnection

enum class UpdateSourceOrigin(val label: String) {
    NONE("None"),
    GITHUB_RELEASES("GitHub Releases"),
    FIRESTORE("Cloud Config"),
    GITHUB_AND_FIRESTORE("GitHub Releases + Cloud Config")
}

enum class ReleaseNoteCategory(val title: String) {
    NEW_FEATURES("New Features"),
    PERFORMANCE("Performance Improvements"),
    BUG_FIXES("Bug Fixes"),
    SECURITY("Security Improvements"),
    HIGHLIGHTS("Release Notes")
}

data class CategorizedReleaseNotes(
    val category: ReleaseNoteCategory,
    val items: List<String>
)

data class GitHubReleaseCheckResult(
    val info: AppUpdateInfo?,
    val shaAssetUrl: String = ""
)

object GitHubReleaseUpdateChecker {

    const val GITHUB_OWNER = "jahedhossen676-beep"
    const val GITHUB_REPO = "IP-TV-Channel-App"
    const val LATEST_RELEASE_API_URL =
        "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
    const val RELEASES_LIST_API_URL =
        "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases?per_page=8"

    private const val APK_ASSET_NAME = "app-debug.apk"
    private const val SHA_ASSET_NAME = "app-debug.apk.sha256"
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val MAX_API_REDIRECTS = 4

    // Matches tags like v1.2-b3 or v1.2-b3-r14-11b32d48 or v1.2-b3-r14a2-11b32d48
    private val CI_TAG_REGEX = Regex(
        "^v([A-Za-z0-9._-]+?)-b(\\d+)(?:-r\\d+(?:a\\d+)?-[0-9a-fA-F]+)?$",
        RegexOption.IGNORE_CASE
    )
    private val BODY_VER_CODE_REGEX = Regex(
        "(?:Version\\s*Code)\\s*[:*]*(?:\\s*`?)(\\d+)(?:`?)",
        RegexOption.IGNORE_CASE
    )
    private val BODY_VER_NAME_REGEX = Regex(
        "(?:Version\\s*Name)\\s*[:*]*(?:\\s*`?)([A-Za-z0-9._-]+)(?:`?)",
        RegexOption.IGNORE_CASE
    )
    private val BODY_SHA256_REGEX = Regex(
        "SHA-256[^\\r\\n]{0,40}?\\b([0-9a-fA-F]{64})\\b",
        RegexOption.IGNORE_CASE
    )
    private val PLAIN_SHA256_REGEX = Regex("\\b([0-9a-fA-F]{64})\\b")

    fun parseSingleReleaseJson(rawJson: String): GitHubReleaseCheckResult? {
        val obj = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
        return parseReleaseObject(obj)
    }

    fun parseReleasesArrayJson(rawJson: String): GitHubReleaseCheckResult? {
        val arr = runCatching { JSONArray(rawJson) }.getOrNull() ?: return null
        var best: GitHubReleaseCheckResult? = null
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val candidate = parseReleaseObject(obj) ?: continue
            val candidateCode = candidate.info?.latestVersionCode ?: continue
            val bestCode = best?.info?.latestVersionCode ?: -1
            if (candidateCode > bestCode) {
                best = candidate
            }
        }
        return best
    }

    private fun parseReleaseObject(obj: JSONObject): GitHubReleaseCheckResult? {
        if (obj.optBoolean("draft", false)) return null
        if (obj.optBoolean("prerelease", false)) return null

        val tagName = obj.optString("tag_name").trim()
        val releaseName = obj.optString("name").trim()
        val body = obj.optString("body").orEmpty()
        val assets = obj.optJSONArray("assets") ?: return null

        var apkAsset: JSONObject? = null
        var shaAssetUrl = ""
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name").trim()
            val state = asset.optString("state").trim().lowercase()
            val dlUrl = asset.optString("browser_download_url").trim()
            if (state.isNotEmpty() && state != "uploaded") continue
            if (!AppUpdatePolicy.isSafeUpdateUrl(dlUrl)) continue

            when {
                name.equals(APK_ASSET_NAME, ignoreCase = true) ||
                    (apkAsset == null && name.endsWith(".apk", ignoreCase = true)) -> {
                    apkAsset = asset
                }
                name.equals(SHA_ASSET_NAME, ignoreCase = true) -> {
                    shaAssetUrl = dlUrl
                }
            }
        }

        val apk = apkAsset ?: return null
        val apkUrl = apk.optString("browser_download_url").trim()
        if (!AppUpdatePolicy.isSafeUpdateUrl(apkUrl) ||
            AppUpdatePolicy.isGitHubReleaseHtmlPageUrl(apkUrl)
        ) {
            return null
        }

        val (parsedName, parsedCode) = extractVersionMetadata(tagName, body)
        if (parsedCode <= 0 || parsedName.isBlank()) return null

        val assetDigest = apk.optString("digest").trim()
        val shaFromAsset = if (assetDigest.startsWith("sha256:", ignoreCase = true)) {
            assetDigest.substring(7).trim().lowercase().takeIf { AppUpdatePolicy.isValidSha256Hex(it) }.orEmpty()
        } else {
            ""
        }
        val shaFromBody = BODY_SHA256_REGEX.find(body)?.groupValues?.getOrNull(1)
            ?.lowercase()
            ?.takeIf { AppUpdatePolicy.isValidSha256Hex(it) }
            .orEmpty()
        val resolvedSha = shaFromAsset.ifBlank { shaFromBody }

        val publishedAtMs = parseIsoTimestampMs(obj.optString("published_at"))
        val cleanNotes = sanitizeReleaseNotesForUser(body)
        val cleanTitle = sanitizeUpdateTitleForUser(releaseName, parsedName)
        val info = AppUpdateInfo(
            latestVersionCode = parsedCode,
            latestVersionName = parsedName,
            updateTitle = cleanTitle.take(AppUpdatePolicy.MAX_TITLE_LENGTH),
            releaseNotes = cleanNotes,
            updateUrl = apkUrl,
            forceUpdate = false,
            sha256 = resolvedSha,
            fileSize = apk.optLong("size", 0L).coerceAtLeast(0L),
            minSupportedVersion = 0,
            publishedAt = publishedAtMs
        )
        return GitHubReleaseCheckResult(info = info, shaAssetUrl = shaAssetUrl)
    }

    internal fun extractVersionMetadata(tagName: String, body: String): Pair<String, Int> {
        val tagMatch = CI_TAG_REGEX.matchEntire(tagName.trim())
        val codeFromTag = tagMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
        val nameFromTag = tagMatch?.groupValues?.getOrNull(1)?.trim().orEmpty()

        val codeFromBody = BODY_VER_CODE_REGEX.find(body)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val nameFromBody = BODY_VER_NAME_REGEX.find(body)?.groupValues?.getOrNull(1)?.trim().orEmpty()

        val fallbackName = tagName.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore("-")
            .trim()

        val finalCode = if (codeFromTag > 0) codeFromTag else codeFromBody
        val finalName = nameFromTag.ifBlank { nameFromBody }.ifBlank { fallbackName }
        return finalName to finalCode
    }

    private fun parseIsoTimestampMs(raw: String): Long {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return 0L
        val patterns = arrayOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX"
        )
        val utc = TimeZone.getTimeZone("UTC")
        for (pattern in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = utc
                    isLenient = false
                }.parse(trimmed)?.time
            }.getOrNull()
            if (parsed != null && parsed > 0L) {
                return parsed
            }
        }
        return 0L
    }

    private val URL_IN_TEXT_REGEX = Regex("https?://\\S+", RegexOption.IGNORE_CASE)

    fun sanitizeUpdateTitleForUser(rawTitle: String, versionName: String): String {
        val trimmed = rawTitle.trim()
        val lower = trimmed.lowercase()
        val containsTechnical = trimmed.isEmpty() ||
            lower.contains("github") ||
            lower.contains("debug apk") ||
            lower.contains(".apk") ||
            lower.contains("sha-256") ||
            lower.contains("sha256") ||
            lower.contains("build report") ||
            PLAIN_SHA256_REGEX.containsMatchIn(trimmed)
        return if (containsTechnical) {
            "Update Available"
        } else {
            trimmed
        }
    }

    fun sanitizeReleaseNotesForUser(rawNotes: String): String {
        val compact = rawNotes.lines()
            .filterNot { line ->
                val lower = line.trim().lowercase()
                lower.contains("debug apk") ||
                    lower.contains("build status") ||
                    lower.contains("build report") ||
                    lower.contains("application id") ||
                    lower.contains("package name") ||
                    lower.contains("sha-256") ||
                    lower.contains("sha256") ||
                    lower.contains("checksum") ||
                    lower.contains("signing certificate") ||
                    lower.contains("version name") ||
                    lower.contains("version code") ||
                    lower.contains("file size") ||
                    lower.contains("artifact") ||
                    lower.contains("github") ||
                    lower.contains("workflow") ||
                    lower.contains("commit:") ||
                    lower.contains("branch:") ||
                    lower.contains("repository:") ||
                    lower.contains("browser_download_url") ||
                    lower.contains(".apk") ||
                    URL_IN_TEXT_REGEX.containsMatchIn(lower) ||
                    PLAIN_SHA256_REGEX.containsMatchIn(line)
            }
            .joinToString("\n")
            .trim()
        return compact.take(AppUpdatePolicy.MAX_RELEASE_NOTES_LENGTH)
    }

    /**
     * Groups ONLY genuine release-note lines into clear user-facing sections
     * (New Features, Performance Improvements, Bug Fixes, Security Improvements).
     * Never invents or fabricates entries when source notes are empty.
     */
    fun parseCategorizedReleaseNotes(rawNotes: String): List<CategorizedReleaseNotes> {
        val clean = sanitizeReleaseNotesForUser(rawNotes)
        if (clean.isBlank()) return emptyList()

        val buckets = LinkedHashMap<ReleaseNoteCategory, MutableList<String>>()
        var activeHeadingCategory: ReleaseNoteCategory? = null

        clean.lines().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) return@forEach

            val headingCandidate = trimmed
                .removePrefix("###")
                .removePrefix("##")
                .removePrefix("#")
                .trim()
                .trim('*')
                .trimEnd(':')
                .trim()
            val matchedHeading = matchReleaseCategoryHeading(headingCandidate)
            val looksLikeHeading = trimmed.startsWith("#") ||
                (trimmed.endsWith(":") && trimmed.length <= 42) ||
                (trimmed.startsWith("**") && trimmed.endsWith("**") && trimmed.length <= 46)
            if (matchedHeading != null && looksLikeHeading) {
                activeHeadingCategory = matchedHeading
                return@forEach
            }

            val itemText = trimmed
                .removePrefix("- ")
                .removePrefix("* ")
                .removePrefix("• ")
                .trim()
            if (itemText.isEmpty()) return@forEach

            val itemCategory = activeHeadingCategory ?: inferCategoryFromLine(itemText)
            buckets.getOrPut(itemCategory) { mutableListOf() }.add(itemText)
        }

        val ordered = listOf(
            ReleaseNoteCategory.NEW_FEATURES,
            ReleaseNoteCategory.PERFORMANCE,
            ReleaseNoteCategory.BUG_FIXES,
            ReleaseNoteCategory.SECURITY,
            ReleaseNoteCategory.HIGHLIGHTS
        )
        return ordered.mapNotNull { cat ->
            val items = buckets[cat]?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            CategorizedReleaseNotes(category = cat, items = items)
        }
    }

    private fun matchReleaseCategoryHeading(candidate: String): ReleaseNoteCategory? {
        val lower = candidate.lowercase()
        return when {
            lower == "new features" || lower == "features" || lower == "what's new" || lower == "added" ->
                ReleaseNoteCategory.NEW_FEATURES
            lower == "performance" || lower == "performance improvements" || lower == "improvements" || lower == "optimization" ->
                ReleaseNoteCategory.PERFORMANCE
            lower == "bug fixes" || lower == "fixes" || lower == "bugfix" || lower == "resolved issues" ->
                ReleaseNoteCategory.BUG_FIXES
            lower == "security" || lower == "security improvements" || lower == "security fixes" ->
                ReleaseNoteCategory.SECURITY
            else -> null
        }
    }

    private fun inferCategoryFromLine(line: String): ReleaseNoteCategory {
        val lower = line.lowercase()
        return when {
            lower.startsWith("feat") || lower.contains("new feature") || lower.contains("added ") || lower.contains("introduced ") ->
                ReleaseNoteCategory.NEW_FEATURES
            lower.contains("security") || lower.contains("encrypt") || lower.contains("privacy") || lower.contains("protect") || lower.contains("safe") ->
                ReleaseNoteCategory.SECURITY
            lower.contains("fix") || lower.contains("bug") || lower.contains("crash") || lower.contains("issue") || lower.contains("resolved") ->
                ReleaseNoteCategory.BUG_FIXES
            lower.contains("performance") || lower.contains("faster") || lower.contains("speed") || lower.contains("boost") ||
                lower.contains("smooth") || lower.contains("optimiz") || lower.contains("memory") || lower.contains("battery") ->
                ReleaseNoteCategory.PERFORMANCE
            else -> ReleaseNoteCategory.HIGHLIGHTS
        }
    }

    fun mergeUpdateSources(
        currentVersionCode: Int,
        githubInfo: AppUpdateInfo?,
        firestoreInfo: AppUpdateInfo?
    ): Pair<AppUpdateInfo?, UpdateSourceOrigin> {
        val ghValid = githubInfo?.takeIf {
            AppUpdatePolicy.isUpdateAvailable(currentVersionCode, it)
        }
        val fsValid = firestoreInfo?.takeIf {
            AppUpdatePolicy.isUpdateAvailable(currentVersionCode, it)
        }
        return when {
            ghValid == null && fsValid == null -> null to UpdateSourceOrigin.NONE
            ghValid != null && fsValid == null -> ghValid to UpdateSourceOrigin.GITHUB_RELEASES
            ghValid == null && fsValid != null -> fsValid to UpdateSourceOrigin.FIRESTORE
            ghValid != null && fsValid != null -> {
                when {
                    fsValid.latestVersionCode > ghValid.latestVersionCode -> {
                        val forced = AppUpdatePolicy.isForceUpdateRequired(currentVersionCode, fsValid)
                        fsValid.copy(forceUpdate = forced) to UpdateSourceOrigin.FIRESTORE
                    }
                    ghValid.latestVersionCode > fsValid.latestVersionCode -> {
                        val forcedByMin = fsValid.minSupportedVersion > currentVersionCode
                        ghValid.copy(
                            forceUpdate = ghValid.forceUpdate || forcedByMin,
                            minSupportedVersion = fsValid.minSupportedVersion
                        ) to UpdateSourceOrigin.GITHUB_RELEASES
                    }
                    else -> {
                        val mergedSha = ghValid.sha256.ifBlank { fsValid.sha256 }
                        val mergedSize = if (ghValid.fileSize > 0L) ghValid.fileSize else fsValid.fileSize
                        val mergedTitle = fsValid.updateTitle.takeIf {
                            it.isNotBlank() && it != "New Update Available"
                        } ?: ghValid.updateTitle
                        val mergedNotes = fsValid.releaseNotes.takeIf { it.isNotBlank() } ?: ghValid.releaseNotes
                        ghValid.copy(
                            updateTitle = mergedTitle,
                            releaseNotes = mergedNotes,
                            sha256 = mergedSha,
                            fileSize = mergedSize,
                            forceUpdate = ghValid.forceUpdate || AppUpdatePolicy.isForceUpdateRequired(currentVersionCode, fsValid),
                            minSupportedVersion = maxOf(ghValid.minSupportedVersion, fsValid.minSupportedVersion)
                        ) to UpdateSourceOrigin.GITHUB_AND_FIRESTORE
                    }
                }
            }
            else -> null to UpdateSourceOrigin.NONE
        }
    }

    suspend fun fetchLatestRelease(): Result<AppUpdateInfo?> = withContext(Dispatchers.IO) {
        try {
            val latestJson = executeHttpsGet(LATEST_RELEASE_API_URL, acceptJson = true)
            var parsed = latestJson?.let { parseSingleReleaseJson(it) }
            if (parsed == null) {
                val listJson = executeHttpsGet(RELEASES_LIST_API_URL, acceptJson = true)
                parsed = listJson?.let { parseReleasesArrayJson(it) }
            }
            val result = parsed ?: return@withContext Result.success(null)
            var info = result.info ?: return@withContext Result.success(null)
            if (info.sha256.isBlank() && result.shaAssetUrl.isNotBlank()) {
                val shaText = executeHttpsGet(result.shaAssetUrl, acceptJson = false)
                val fetchedSha = shaText?.let { PLAIN_SHA256_REGEX.find(it)?.groupValues?.getOrNull(1) }
                    ?.lowercase()
                    ?.takeIf { AppUpdatePolicy.isValidSha256Hex(it) }
                if (!fetchedSha.isNullOrBlank()) {
                    info = info.copy(sha256 = fetchedSha)
                }
            }
            Result.success(info)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun executeHttpsGet(initialUrl: String, acceptJson: Boolean): String? {
        var currentUrl = initialUrl
        for (hop in 0 until MAX_API_REDIRECTS) {
            if (!AppUpdatePolicy.isSafeRedirectUrl(currentUrl)) return null
            val conn = (URL(currentUrl).openConnection() as? HttpsURLConnection) ?: return null
            try {
                conn.connectTimeout = CONNECT_TIMEOUT_MS
                conn.readTimeout = READ_TIMEOUT_MS
                conn.requestMethod = "GET"
                conn.instanceFollowRedirects = false
                conn.useCaches = false
                conn.setRequestProperty("User-Agent", "IpTvChannel-Android-Updater/1.2")
                conn.setRequestProperty(
                    "Accept",
                    if (acceptJson) "application/vnd.github+json" else "text/plain, */*;q=0.1"
                )
                if (acceptJson) {
                    conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                }
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location").orEmpty().trim()
                    when (val res = AppUpdatePolicy.resolveAndValidateRedirectUrl(currentUrl, location)) {
                        is AppUpdatePolicy.RedirectResolution.Allowed -> {
                            currentUrl = res.url
                            continue
                        }
                        is AppUpdatePolicy.RedirectResolution.Blocked -> {
                            throw SecurityException(res.reason)
                        }
                    }
                }
                if (code == HttpsURLConnection.HTTP_NOT_FOUND) {
                    return null
                }
                if (code !in 200..299) {
                    throw IllegalStateException("GitHub API returned HTTP $code")
                }
                return conn.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    reader.readText()
                }
            } finally {
                runCatching { conn.disconnect() }
            }
        }
        return null
    }
}
