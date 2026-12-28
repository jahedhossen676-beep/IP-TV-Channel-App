package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import com.example.data.model.AutoSyncTelemetry
import com.example.data.model.Channel
import com.example.data.model.ChannelStatus
import com.example.data.model.FavoriteChannel
import com.example.data.model.PlaybackMethod
import com.example.data.model.SyncImportHistorySnapshot
import com.example.data.model.SyncImportRecordItem
import com.example.data.model.WatchHistoryEntry
import com.example.playback.AuthorizedStreamConfig
import com.example.playback.OfficialBroadcasterIntegration
import com.example.playback.PlaybackChecklistCodec
import com.example.playback.PlaybackVerificationChecklist
import com.example.playback.VideoQualityPreference
import com.example.ui.strings.AppLanguage
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "iptv_preferences",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

object GuestLocalStorageCodec {
    private const val MAX_ENTRIES = 200

    fun encodeFavorites(list: List<FavoriteChannel>): String {
        val arr = JSONArray()
        list.take(MAX_ENTRIES).forEach { fav ->
            val obj = JSONObject()
                .put("id", fav.id.ifBlank { fav.channelId })
                .put("channelId", fav.channelId)
                .put("channelName", fav.channelName)
                .put("logoUrl", fav.logoUrl)
                .put("countryCode", fav.countryCode)
                .put("countryName", fav.countryName)
                .put("category", fav.category)
                .put("language", fav.language)
                .put("streamUrl", fav.streamUrl)
                .put("streamFormat", fav.streamFormat)
                .put("playbackMethod", fav.playbackMethod)
                .put("youtubeChannelId", fav.youtubeChannelId)
                .put("youtubeVideoId", fav.youtubeVideoId)
                .put("createdAtMs", fav.createdAt?.toDate()?.time ?: 0L)
            arr.put(obj)
        }
        return arr.toString()
    }

    fun decodeFavorites(raw: String?): List<FavoriteChannel> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<FavoriteChannel>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val channelId = obj.optString("channelId").trim()
                if (channelId.isEmpty()) continue
                val createdMs = obj.optLong("createdAtMs", 0L)
                out.add(
                    FavoriteChannel(
                        id = obj.optString("id").ifBlank { channelId },
                        channelId = channelId,
                        channelName = obj.optString("channelName"),
                        logoUrl = obj.optString("logoUrl"),
                        countryCode = obj.optString("countryCode"),
                        countryName = obj.optString("countryName"),
                        category = obj.optString("category"),
                        language = obj.optString("language"),
                        streamUrl = obj.optString("streamUrl"),
                        streamFormat = obj.optString("streamFormat").ifBlank { "HLS" },
                        playbackMethod = obj.optString("playbackMethod")
                            .ifBlank { PlaybackMethod.DIRECT_HLS.value },
                        youtubeChannelId = obj.optString("youtubeChannelId"),
                        youtubeVideoId = obj.optString("youtubeVideoId"),
                        createdAt = if (createdMs > 0L) {
                            Timestamp(createdMs / 1000L, ((createdMs % 1000L) * 1_000_000L).toInt())
                        } else null
                    )
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    fun encodeWatchHistory(list: List<WatchHistoryEntry>): String {
        val arr = JSONArray()
        list.take(MAX_ENTRIES).forEach { entry ->
            val obj = JSONObject()
                .put("id", entry.id.ifBlank { entry.channelId })
                .put("channelId", entry.channelId)
                .put("channelName", entry.channelName)
                .put("logoUrl", entry.logoUrl)
                .put("countryCode", entry.countryCode)
                .put("countryName", entry.countryName)
                .put("category", entry.category)
                .put("language", entry.language)
                .put("streamUrl", entry.streamUrl)
                .put("streamFormat", entry.streamFormat)
                .put("playbackMethod", entry.playbackMethod)
                .put("youtubeChannelId", entry.youtubeChannelId)
                .put("youtubeVideoId", entry.youtubeVideoId)
                .put("watchCount", entry.watchCount.coerceAtLeast(1L))
                .put("createdAtMs", entry.createdAt?.toDate()?.time ?: 0L)
                .put("updatedAtMs", entry.updatedAt?.toDate()?.time ?: 0L)
            arr.put(obj)
        }
        return arr.toString()
    }

    fun decodeWatchHistory(raw: String?): List<WatchHistoryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<WatchHistoryEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val channelId = obj.optString("channelId").trim()
                if (channelId.isEmpty()) continue
                val createdMs = obj.optLong("createdAtMs", 0L)
                val updatedMs = obj.optLong("updatedAtMs", 0L)
                out.add(
                    WatchHistoryEntry(
                        id = obj.optString("id").ifBlank { channelId },
                        channelId = channelId,
                        channelName = obj.optString("channelName"),
                        logoUrl = obj.optString("logoUrl"),
                        countryCode = obj.optString("countryCode"),
                        countryName = obj.optString("countryName"),
                        category = obj.optString("category"),
                        language = obj.optString("language"),
                        streamUrl = obj.optString("streamUrl"),
                        streamFormat = obj.optString("streamFormat").ifBlank { "HLS" },
                        playbackMethod = obj.optString("playbackMethod")
                            .ifBlank { PlaybackMethod.DIRECT_HLS.value },
                        youtubeChannelId = obj.optString("youtubeChannelId"),
                        youtubeVideoId = obj.optString("youtubeVideoId"),
                        watchCount = obj.optLong("watchCount", 1L).coerceAtLeast(1L),
                        createdAt = if (createdMs > 0L) {
                            Timestamp(createdMs / 1000L, ((createdMs % 1000L) * 1_000_000L).toInt())
                        } else null,
                        updatedAt = if (updatedMs > 0L) {
                            Timestamp(updatedMs / 1000L, ((updatedMs % 1000L) * 1_000_000L).toInt())
                        } else null
                    )
                )
            }
            out
        }.getOrDefault(emptyList())
    }

    fun encodeCustomChannels(list: List<Channel>): String {
        val arr = JSONArray()
        list.take(1500).forEach { ch ->
            arr.put(
                JSONObject()
                    .put("id", ch.id)
                    .put("name", ch.name)
                    .put("logoUrl", ch.logoUrl)
                    .put("countryCode", ch.countryCode)
                    .put("countryName", ch.countryName)
                    .put("countryFlag", ch.countryFlag)
                    .put("category", ch.category)
                    .put("language", ch.language)
                    .put("networkType", ch.networkType)
                    .put("description", ch.description)
                    .put("streamUrl", ch.streamUrl)
                    .put("streamFormat", ch.streamFormat)
                    .put("playbackMethod", ch.playbackMethod)
                    .put("source", ch.source)
            )
        }
        return arr.toString()
    }

    fun decodeCustomChannels(raw: String?): List<Channel> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = ArrayList<Channel>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val streamUrl = obj.optString("streamUrl").trim()
                if (id.isEmpty() || streamUrl.isEmpty()) continue
                val name = obj.optString("name").ifBlank { "Live Channel" }
                out.add(
                    Channel(
                        id = id,
                        name = name,
                        logoUrl = obj.optString("logoUrl"),
                        countryCode = obj.optString("countryCode").ifBlank { "INT" },
                        countryName = obj.optString("countryName").ifBlank { "Custom Playlist" },
                        countryFlag = obj.optString("countryFlag").ifBlank { "📡" },
                        category = obj.optString("category").ifBlank { "Live TV" },
                        language = obj.optString("language").ifBlank { "Multi" },
                        networkType = obj.optString("networkType").ifBlank { "Public" },
                        description = obj.optString("description"),
                        streamUrl = streamUrl,
                        streamFormat = obj.optString("streamFormat").ifBlank { "HLS" },
                        playbackMethod = obj.optString("playbackMethod").ifBlank { PlaybackMethod.DIRECT_HLS.value },
                        status = ChannelStatus.ACTIVE.value,
                        source = obj.optString("source").ifBlank { "m3u" },
                        nameLower = name.lowercase()
                    )
                )
            }
            out
        }.getOrDefault(emptyList())
    }
}

class AppPreferences(private val context: Context) {

    private val darkModeKey = booleanPreferencesKey("dark_mode")
    private val languageKey = stringPreferencesKey("app_language")
    private val backgroundPlayKey = booleanPreferencesKey("background_play_enabled")
    private val preferredQualityKey = stringPreferencesKey("preferred_video_quality")
    private val authorizedStreamsKey = stringPreferencesKey("authorized_official_streams_json")
    private val playbackChecklistsKey = stringPreferencesKey("playback_checklists_json")
    private val monitorIntervalKey = longPreferencesKey("monitor_interval_minutes")
    private val guestFavoritesKey = stringPreferencesKey("guest_favorites_json")
    private val guestWatchHistoryKey = stringPreferencesKey("guest_watch_history_json")
    private val guestModeKey = booleanPreferencesKey("guest_mode_enabled")
    private val lastTopLevelRouteKey = stringPreferencesKey("last_top_level_route")
    private val lastAutoSyncTimeMsKey = longPreferencesKey("last_auto_sync_time_ms")
    private val autoSyncTelemetryJsonKey = stringPreferencesKey("auto_sync_telemetry_json")
    private val syncImportHistoryJsonKey = stringPreferencesKey("sync_import_history_json")
    private val savedUpdateApkUrlKey = stringPreferencesKey("saved_update_apk_url")
    private val savedUpdateSha256Key = stringPreferencesKey("saved_update_sha256")
    private val customLiveChannelsKey = stringPreferencesKey("custom_live_channels_json")
    private val xtreamServerUrlKey = stringPreferencesKey("xtream_server_url")
    private val xtreamUsernameKey = stringPreferencesKey("xtream_username")
    private val cachedAdminUidKey = stringPreferencesKey("cached_admin_uid")
    private val cachedAdminVerifiedAtMsKey = longPreferencesKey("cached_admin_verified_at_ms")
    private val cachedCatalogTotalKey = longPreferencesKey("cached_catalog_total")
    private val cachedCatalogPlayableKey = longPreferencesKey("cached_catalog_playable")

    private val safeDataFlow: Flow<Preferences> = context.dataStore.data.catch { err ->
        if (err is IOException) {
            emit(emptyPreferences())
        } else {
            throw err
        }
    }

    val darkModeFlow: Flow<Boolean> = safeDataFlow.map { prefs ->
        prefs[darkModeKey] ?: true
    }

    val languageFlow: Flow<AppLanguage> = safeDataFlow.map { prefs ->
        val code = prefs[languageKey] ?: AppLanguage.EN.code
        AppLanguage.entries.firstOrNull { it.code == code } ?: AppLanguage.EN
    }

    val backgroundPlayFlow: Flow<Boolean> = safeDataFlow.map { prefs ->
        prefs[backgroundPlayKey] ?: true
    }

    val preferredQualityFlow: Flow<VideoQualityPreference> = safeDataFlow.map { prefs ->
        VideoQualityPreference.fromKey(prefs[preferredQualityKey])
    }

    val authorizedStreamsFlow: Flow<Map<String, AuthorizedStreamConfig>> = safeDataFlow.map { prefs ->
        val map = OfficialBroadcasterIntegration.decodeOverrides(prefs[authorizedStreamsKey])
        OfficialBroadcasterIntegration.syncRuntimeRegistry(map)
        map
    }

    val playbackChecklistsFlow: Flow<Map<String, PlaybackVerificationChecklist>> = safeDataFlow.map { prefs ->
        PlaybackChecklistCodec.decodeMap(prefs[playbackChecklistsKey])
    }

    val monitorIntervalMinutesFlow: Flow<Long> = safeDataFlow.map { prefs ->
        (prefs[monitorIntervalKey] ?: 30L).coerceIn(5L, 240L)
    }

    val guestFavoritesFlow: Flow<List<FavoriteChannel>> = safeDataFlow.map { prefs ->
        GuestLocalStorageCodec.decodeFavorites(prefs[guestFavoritesKey])
    }

    val guestWatchHistoryFlow: Flow<List<WatchHistoryEntry>> = safeDataFlow.map { prefs ->
        GuestLocalStorageCodec.decodeWatchHistory(prefs[guestWatchHistoryKey])
    }

    val guestModeFlow: Flow<Boolean> = safeDataFlow.map { prefs ->
        prefs[guestModeKey] ?: false
    }

    val lastTopLevelRouteFlow: Flow<String> = safeDataFlow.map { prefs ->
        prefs[lastTopLevelRouteKey] ?: "home"
    }

    val lastAutoSyncTimeMsFlow: Flow<Long> = safeDataFlow.map { prefs ->
        prefs[lastAutoSyncTimeMsKey] ?: 0L
    }

    val savedUpdateApkUrlFlow: Flow<String> = safeDataFlow.map { prefs ->
        prefs[savedUpdateApkUrlKey].orEmpty()
    }

    val savedUpdateSha256Flow: Flow<String> = safeDataFlow.map { prefs ->
        prefs[savedUpdateSha256Key].orEmpty()
    }

    val customLiveChannelsFlow: Flow<List<Channel>> = safeDataFlow.map { prefs ->
        GuestLocalStorageCodec.decodeCustomChannels(prefs[customLiveChannelsKey])
    }

    val savedXtreamConnectionFlow: Flow<Pair<String, String>> = safeDataFlow.map { prefs ->
        (prefs[xtreamServerUrlKey].orEmpty()) to (prefs[xtreamUsernameKey].orEmpty())
    }

    val cachedAdminUidFlow: Flow<String> = safeDataFlow.map { prefs ->
        prefs[cachedAdminUidKey].orEmpty()
    }

    val cachedAdminVerifiedAtMsFlow: Flow<Long> = safeDataFlow.map { prefs ->
        (prefs[cachedAdminVerifiedAtMsKey] ?: 0L).coerceAtLeast(0L)
    }

    val cachedCatalogCountsFlow: Flow<Pair<Long, Long>> = safeDataFlow.map { prefs ->
        (prefs[cachedCatalogTotalKey] ?: 0L).coerceAtLeast(0L) to
            (prefs[cachedCatalogPlayableKey] ?: 0L).coerceAtLeast(0L)
    }

    val autoSyncTelemetryFlow: Flow<AutoSyncTelemetry> = safeDataFlow.map { prefs ->
        val raw = prefs[autoSyncTelemetryJsonKey]
        if (raw.isNullOrBlank()) {
            AutoSyncTelemetry()
        } else {
            runCatching {
                val obj = JSONObject(raw)
                val ts = obj.optLong("lastSyncTimeMs", 0L)
                AutoSyncTelemetry(
                    source = obj.optString("source", "Bundled + Firestore"),
                    lastSyncTimeMs = ts.takeIf { it > 0L },
                    newlyAdded = obj.optInt("newlyAdded", 0),
                    updated = obj.optInt("updated", 0),
                    skippedDuplicates = obj.optInt("skippedDuplicates", 0),
                    failedImports = obj.optInt("failedImports", 0),
                    currentDatabaseCount = obj.optInt("currentDatabaseCount", 0),
                    progressPercent = obj.optInt("progressPercent", 0),
                    status = obj.optString("status", "Idle"),
                    lastError = obj.optString("lastError", "")
                )
            }.getOrDefault(AutoSyncTelemetry())
        }
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[darkModeKey] = enabled
        }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { prefs ->
            prefs[languageKey] = language.code
        }
    }

    suspend fun setBackgroundPlay(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[backgroundPlayKey] = enabled
        }
    }

    suspend fun setPreferredQuality(quality: VideoQualityPreference) {
        context.dataStore.edit { prefs ->
            prefs[preferredQualityKey] = quality.key
        }
    }

    suspend fun saveAuthorizedStream(config: AuthorizedStreamConfig) {
        OfficialBroadcasterIntegration.registerRuntimeOverride(config)
        context.dataStore.edit { prefs ->
            val current = OfficialBroadcasterIntegration.decodeOverrides(prefs[authorizedStreamsKey]).toMutableMap()
            current[config.channelId] = config
            prefs[authorizedStreamsKey] = OfficialBroadcasterIntegration.encodeOverrides(current)
        }
    }

    suspend fun clearAuthorizedStream(channelId: String) {
        context.dataStore.edit { prefs ->
            val current = OfficialBroadcasterIntegration.decodeOverrides(prefs[authorizedStreamsKey]).toMutableMap()
            current.remove(channelId)?.let { removed ->
                OfficialBroadcasterIntegration.unregisterRuntimeOverride(removed.streamUrl)
            }
            prefs[authorizedStreamsKey] = OfficialBroadcasterIntegration.encodeOverrides(current)
        }
    }

    suspend fun savePlaybackChecklist(checklist: PlaybackVerificationChecklist) {
        context.dataStore.edit { prefs ->
            val current = PlaybackChecklistCodec.decodeMap(prefs[playbackChecklistsKey]).toMutableMap()
            current[checklist.channelId] = checklist
            prefs[playbackChecklistsKey] = PlaybackChecklistCodec.encodeMap(current)
        }
    }

    suspend fun clearPlaybackChecklist(channelId: String) {
        context.dataStore.edit { prefs ->
            val current = PlaybackChecklistCodec.decodeMap(prefs[playbackChecklistsKey]).toMutableMap()
            current.remove(channelId)
            prefs[playbackChecklistsKey] = PlaybackChecklistCodec.encodeMap(current)
        }
    }

    suspend fun recordYouTubeTelemetry(
        channelId: String,
        channelName: String,
        onReadyFired: Boolean = false,
        stateCode: Int? = null,
        errorCode: Int? = null,
        errorMessage: String = "",
        firstFrameConfirmed: Boolean = false,
        isBufferingEvent: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ) {
        context.dataStore.edit { prefs ->
            val current = PlaybackChecklistCodec.decodeMap(prefs[playbackChecklistsKey]).toMutableMap()
            val prev = current[channelId] ?: PlaybackVerificationChecklist(
                channelId = channelId,
                channelName = channelName,
                playbackMethod = PlaybackMethod.YOUTUBE_EMBED.value
            )
            val mergedReady = prev.ytOnReadyFired || onReadyFired
            val mergedState = stateCode ?: prev.ytLastStateCode
            val mergedFirstFrame = prev.autoFirstFrameObserved || firstFrameConfirmed || stateCode == 1
            // Clear stale error ONLY when real video playback starts (state == 1 / firstFrameConfirmed)
            val mergedErrorCode = when {
                firstFrameConfirmed || stateCode == 1 -> null
                errorCode != null -> errorCode
                else -> prev.ytErrorCode
            }
            val mergedErrorMsg = when {
                firstFrameConfirmed || stateCode == 1 -> ""
                errorMessage.isNotBlank() -> errorMessage
                else -> prev.autoLastError
            }
            val derivedStatus = com.example.playback.classifyYouTubeVerificationStatus(
                onReadyFired = mergedReady,
                lastStateCode = mergedState,
                errorCode = mergedErrorCode,
                firstFrameObserved = mergedFirstFrame
            )
            val preservedManualExternal =
                prev.ytVerificationStatus == com.example.playback.YouTubeVerificationStatus.EXTERNAL_YOUTUBE_ONLY.key &&
                    derivedStatus != com.example.playback.YouTubeVerificationStatus.IN_APP_PLAYBACK_WORKING
            val finalStatus = if (preservedManualExternal) {
                com.example.playback.YouTubeVerificationStatus.EXTERNAL_YOUTUBE_ONLY
            } else {
                derivedStatus
            }
            current[channelId] = prev.copy(
                channelName = channelName.ifBlank { prev.channelName },
                playbackMethod = PlaybackMethod.YOUTUBE_EMBED.value,
                autoFirstFrameObserved = mergedFirstFrame,
                autoBufferingEvents = prev.autoBufferingEvents + if (isBufferingEvent) 1 else 0,
                autoLastError = mergedErrorMsg,
                updatedAtMs = nowMs,
                deviceModel = com.example.playback.currentDeviceModelLabel(),
                androidVersion = com.example.playback.currentAndroidVersionLabel(),
                testDate = com.example.playback.formatQaTestDate(nowMs),
                ytOnReadyFired = mergedReady,
                ytLastStateCode = mergedState,
                ytErrorCode = mergedErrorCode,
                ytVerificationStatus = finalStatus.key
            )
            prefs[playbackChecklistsKey] = PlaybackChecklistCodec.encodeMap(current)
        }
    }

    suspend fun setMonitorIntervalMinutes(minutes: Long) {
        context.dataStore.edit { prefs ->
            prefs[monitorIntervalKey] = minutes.coerceIn(5L, 240L)
        }
    }

    suspend fun saveGuestFavorites(list: List<FavoriteChannel>) {
        context.dataStore.edit { prefs ->
            prefs[guestFavoritesKey] = GuestLocalStorageCodec.encodeFavorites(list)
        }
    }

    suspend fun saveGuestWatchHistory(list: List<WatchHistoryEntry>) {
        context.dataStore.edit { prefs ->
            prefs[guestWatchHistoryKey] = GuestLocalStorageCodec.encodeWatchHistory(list)
        }
    }

    suspend fun setGuestMode(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[guestModeKey] = enabled
        }
    }

    suspend fun setLastTopLevelRoute(route: String) {
        context.dataStore.edit { prefs ->
            prefs[lastTopLevelRouteKey] = route
        }
    }

    suspend fun saveAutoSyncTelemetry(telemetry: AutoSyncTelemetry) {
        val json = JSONObject()
            .put("source", telemetry.source)
            .put("lastSyncTimeMs", telemetry.lastSyncTimeMs ?: 0L)
            .put("newlyAdded", telemetry.newlyAdded)
            .put("updated", telemetry.updated)
            .put("skippedDuplicates", telemetry.skippedDuplicates)
            .put("failedImports", telemetry.failedImports)
            .put("currentDatabaseCount", telemetry.currentDatabaseCount)
            .put("progressPercent", telemetry.progressPercent)
            .put("status", telemetry.status)
            .put("lastError", telemetry.lastError.take(300))
            .toString()
        context.dataStore.edit { prefs ->
            prefs[autoSyncTelemetryJsonKey] = json
            telemetry.lastSyncTimeMs?.let { if (it > 0L) prefs[lastAutoSyncTimeMsKey] = it }
        }
    }

    val syncImportHistoryFlow: Flow<SyncImportHistorySnapshot> = safeDataFlow.map { prefs ->
        SyncImportHistoryCodec.decode(prefs[syncImportHistoryJsonKey])
    }

    suspend fun saveSyncImportHistory(snapshot: SyncImportHistorySnapshot) {
        val json = SyncImportHistoryCodec.encode(snapshot)
        context.dataStore.edit { prefs ->
            prefs[syncImportHistoryJsonKey] = json
        }
    }

    suspend fun saveUpdateReleaseDefaults(url: String, sha256: String) {
        context.dataStore.edit { prefs ->
            prefs[savedUpdateApkUrlKey] = url.trim()
            prefs[savedUpdateSha256Key] = sha256.trim().lowercase()
        }
    }

    suspend fun saveCustomLiveChannels(channels: List<Channel>) {
        context.dataStore.edit { prefs ->
            prefs[customLiveChannelsKey] = GuestLocalStorageCodec.encodeCustomChannels(channels)
        }
    }

    suspend fun clearCustomLiveChannels() {
        context.dataStore.edit { prefs ->
            prefs.remove(customLiveChannelsKey)
            prefs.remove(xtreamServerUrlKey)
            prefs.remove(xtreamUsernameKey)
        }
    }

    suspend fun saveXtreamConnectionInfo(serverUrl: String, username: String) {
        context.dataStore.edit { prefs ->
            prefs[xtreamServerUrlKey] = serverUrl.trim()
            prefs[xtreamUsernameKey] = username.trim()
        }
    }

    suspend fun setCachedAdminUid(uid: String, verifiedAtMs: Long = System.currentTimeMillis()) {
        val clean = uid.trim()
        if (clean.isEmpty()) return
        context.dataStore.edit { prefs ->
            prefs[cachedAdminUidKey] = clean
            prefs[cachedAdminVerifiedAtMsKey] = verifiedAtMs.coerceAtLeast(0L)
        }
    }

    suspend fun clearCachedAdminUid() {
        context.dataStore.edit { prefs ->
            prefs.remove(cachedAdminUidKey)
            prefs.remove(cachedAdminVerifiedAtMsKey)
        }
    }

    suspend fun saveCachedCatalogCounts(totalChannels: Long, playableChannels: Long) {
        val safeTotal = totalChannels.coerceAtLeast(0L)
        val safePlayable = playableChannels.coerceAtLeast(0L).coerceAtMost(safeTotal)
        context.dataStore.edit { prefs ->
            prefs[cachedCatalogTotalKey] = safeTotal
            prefs[cachedCatalogPlayableKey] = safePlayable
        }
    }
}

object SyncImportHistoryCodec {
    private const val MAX_SAMPLE_ITEMS = 300

    private fun encodeItems(items: List<SyncImportRecordItem>): JSONArray {
        val arr = JSONArray()
        items.take(MAX_SAMPLE_ITEMS).forEach { item ->
            arr.put(
                JSONObject()
                    .put("id", item.id.take(120))
                    .put("name", item.name.take(120))
                    .put("cc", item.countryCode.take(10))
                    .put("reason", item.reason.take(200))
            )
        }
        return arr
    }

    private fun decodeItems(arr: JSONArray?): List<SyncImportRecordItem> {
        if (arr == null) return emptyList()
        val out = ArrayList<SyncImportRecordItem>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id").trim()
            if (id.isEmpty()) continue
            out.add(
                SyncImportRecordItem(
                    id = id,
                    name = obj.optString("name"),
                    countryCode = obj.optString("cc"),
                    reason = obj.optString("reason")
                )
            )
        }
        return out
    }

    fun encode(snapshot: SyncImportHistorySnapshot): String = JSONObject()
        .put("runId", snapshot.runId)
        .put("timestampMs", snapshot.timestampMs)
        .put("sourceLabel", snapshot.sourceLabel.take(80))
        .put("newImportedCount", snapshot.newImportedCount)
        .put("existingKeptCount", snapshot.existingKeptCount)
        .put("failedImportsCount", snapshot.failedImportsCount)
        .put("newImportedItems", encodeItems(snapshot.newImportedItems))
        .put("existingKeptItems", encodeItems(snapshot.existingKeptItems))
        .put("failedImportItems", encodeItems(snapshot.failedImportItems))
        .put("summaryMessage", snapshot.summaryMessage.take(300))
        .toString()

    fun decode(raw: String?): SyncImportHistorySnapshot {
        if (raw.isNullOrBlank()) return SyncImportHistorySnapshot()
        return runCatching {
            val obj = JSONObject(raw)
            SyncImportHistorySnapshot(
                runId = obj.optString("runId"),
                timestampMs = obj.optLong("timestampMs", 0L),
                sourceLabel = obj.optString("sourceLabel").ifBlank { "iptv-org Full Metadata Sync" },
                newImportedCount = obj.optInt("newImportedCount", 0),
                existingKeptCount = obj.optInt("existingKeptCount", 0),
                failedImportsCount = obj.optInt("failedImportsCount", 0),
                newImportedItems = decodeItems(obj.optJSONArray("newImportedItems")),
                existingKeptItems = decodeItems(obj.optJSONArray("existingKeptItems")),
                failedImportItems = decodeItems(obj.optJSONArray("failedImportItems")),
                summaryMessage = obj.optString("summaryMessage")
            )
        }.getOrDefault(SyncImportHistorySnapshot())
    }
}
