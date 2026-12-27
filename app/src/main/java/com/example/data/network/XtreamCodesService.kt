package com.example.data.network

import com.example.data.model.Channel
import com.example.data.model.ChannelStatus
import com.example.data.model.PlaybackMethod
import com.example.data.seed.CatalogSeeder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class XtreamServerInfo(
    val serverUrl: String = "",
    val username: String = "",
    val status: String = "",
    val expDate: String = ""
)

data class XtreamImportResult(
    val serverInfo: XtreamServerInfo,
    val channels: List<Channel>,
    val categoryCount: Int
)

/**
 * Real Xtream Codes Player API v2 client (`player_api.php`).
 * Authenticates provider credentials, fetches live categories and live streams,
 * and maps them cleanly to playable HLS Channel objects.
 */
class XtreamCodesService(
    private val httpClient: OkHttpClient = defaultClient
) {
    suspend fun fetchLiveStreams(
        serverUrl: String,
        username: String,
        password: String
    ): Result<XtreamImportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanBase = serverUrl.trim().trimEnd('/')
            val cleanUser = username.trim()
            val cleanPass = password.trim()

            require(cleanBase.isNotEmpty() && BulkCatalogParser.isSafeHttpUrl(cleanBase)) {
                "Enter a valid http:// or https:// Xtream server URL."
            }
            require(cleanUser.isNotEmpty()) { "Username is required." }
            require(cleanPass.isNotEmpty()) { "Password is required." }

            val encUser = URLEncoder.encode(cleanUser, "UTF-8")
            val encPass = URLEncoder.encode(cleanPass, "UTF-8")
            val pathUser = encUser.replace("+", "%20")
            val pathPass = encPass.replace("+", "%20")
            val authUrl = "$cleanBase/player_api.php?username=$encUser&password=$encPass"

            val authBody = executeGet(authUrl, "Provider authentication")
            val authJson = JSONObject(authBody)
            val userInfo = authJson.optJSONObject("user_info")
                ?: error("Unexpected server response: missing user_info object.")
            val authFlag = userInfo.optInt("auth", 0)
            val accountStatus = userInfo.optString("status", "")
            require(authFlag == 1 || accountStatus.equals("Active", ignoreCase = true)) {
                "Xtream login rejected (status: ${accountStatus.ifBlank { "Unauthorized" }})."
            }

            val categoriesUrl = "$authUrl&action=get_live_categories"
            val categoryMap = runCatching {
                val catBody = executeGet(categoriesUrl, "Fetch live categories").trim()
                val catArr = if (catBody.startsWith("[")) JSONArray(catBody) else JSONArray()
                buildMap<String, String> {
                    for (i in 0 until catArr.length()) {
                        val obj = catArr.optJSONObject(i) ?: continue
                        val id = obj.optString("category_id").trim()
                        val name = obj.optString("category_name").trim()
                        if (id.isNotEmpty() && name.isNotEmpty()) put(id, name)
                    }
                }
            }.getOrDefault(emptyMap())

            val streamsUrl = "$authUrl&action=get_live_streams"
            val streamsBody = executeGet(streamsUrl, "Fetch live streams").trim()
            val streamsArr = if (streamsBody.startsWith("[")) JSONArray(streamsBody) else JSONArray()

            val channels = ArrayList<Channel>(minOf(streamsArr.length(), MAX_XTREAM_CHANNELS))
            for (i in 0 until streamsArr.length()) {
                if (channels.size >= MAX_XTREAM_CHANNELS) break
                val obj = streamsArr.optJSONObject(i) ?: continue
                val streamId = obj.opt("stream_id")?.toString()?.trim().orEmpty()
                val rawName = obj.optString("name").trim()
                if (streamId.isEmpty() || rawName.isEmpty()) continue

                val icon = obj.optString("stream_icon").trim()
                    .takeIf { BulkCatalogParser.isSafeHttpUrl(it) }
                    ?.take(1000)
                    .orEmpty()
                val catId = obj.optString("category_id").trim()
                val rawCatName = categoryMap[catId].orEmpty().ifBlank { "Live TV" }
                val normalizedCategory = CatalogSeeder.normalizeCategoryName(rawCatName)
                val streamUrl = "$cleanBase/live/$pathUser/$pathPass/$streamId.m3u8"

                if (!BulkCatalogParser.isSafeHttpUrl(streamUrl)) continue

                val cleanName = rawName.take(120)
                val safeId = "xtream_${streamId}_${cleanName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(50)}"

                channels += Channel(
                    id = safeId,
                    name = cleanName,
                    logoUrl = icon,
                    countryCode = "INT",
                    countryName = "Xtream Provider",
                    countryFlag = "📡",
                    category = normalizedCategory,
                    language = "Multi",
                    networkType = "Xtream",
                    description = "$rawCatName • Xtream Codes Live Stream".take(240),
                    streamUrl = streamUrl,
                    streamFormat = "HLS",
                    playbackMethod = PlaybackMethod.DIRECT_HLS.value,
                    status = ChannelStatus.ACTIVE.value,
                    healthStatus = "unknown",
                    source = "xtream",
                    nameLower = cleanName.lowercase(),
                    duplicateKey = BulkCatalogParser.computeDuplicateKey("INT", cleanName, streamUrl),
                    streamVerified = false
                )
            }

            require(channels.isNotEmpty()) { "Provider authenticated, but no live streams were returned." }

            XtreamImportResult(
                serverInfo = XtreamServerInfo(
                    serverUrl = cleanBase,
                    username = cleanUser,
                    status = accountStatus.ifBlank { "Active" },
                    expDate = userInfo.optString("exp_date", "")
                ),
                channels = channels,
                categoryCount = categoryMap.size
            )
        }.recoverCatching { err ->
            throw IllegalStateException(redactCredentials(err.message ?: "Xtream Codes login failed."))
        }
    }

    private fun executeGet(url: String, stepLabel: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "IPTVChannelApp/2.0 (Android)")
            .build()
        return httpClient.newCall(request).execute().use { response ->
            when {
                response.code == 401 || response.code == 403 ->
                    error("$stepLabel failed: Invalid username or password (HTTP ${response.code}).")
                !response.isSuccessful ->
                    error("$stepLabel failed: HTTP ${response.code}")
                else -> response.body?.string()?.takeIf { it.isNotBlank() }
                    ?: error("$stepLabel returned an empty response.")
            }
        }
    }

    companion object {
        private const val MAX_XTREAM_CHANNELS = 3000

        internal fun redactCredentials(raw: String): String =
            raw.replace(Regex("(username|password)=[^&\\s]+", RegexOption.IGNORE_CASE), "$1=***")

        private val defaultClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .followRedirects(true)
                .applySafeNetworkPolicy(requireHttps = false)
                .build()
        }
    }
}
