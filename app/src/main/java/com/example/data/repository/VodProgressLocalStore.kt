package com.example.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.example.data.model.MediaPlaybackProgress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lightweight local persistence for Guest Mode Continue Watching & Watch Progress.
 * Ensures guest users retain episode/movie resume positions across sessions without Firestore.
 */
class VodProgressLocalStore(context: Context? = null) {

    private val prefs: SharedPreferences? =
        context?.applicationContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _progress = MutableStateFlow(loadInitial())
    val progress: StateFlow<List<MediaPlaybackProgress>> = _progress.asStateFlow()

    private fun loadInitial(): List<MediaPlaybackProgress> {
        val raw = prefs?.getString(KEY_PROGRESS_JSON, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val progId = o.optString("progressId")
                    val mediaId = o.optString("mediaId")
                    if (progId.isBlank() || mediaId.isBlank()) continue
                    add(
                        MediaPlaybackProgress(
                            id = progId,
                            progressId = progId,
                            mediaId = mediaId,
                            contentType = o.optString("contentType"),
                            episodeId = o.optString("episodeId"),
                            seasonNumber = o.optInt("seasonNumber", 0),
                            episodeNumber = o.optInt("episodeNumber", 0),
                            title = o.optString("title"),
                            episodeTitle = o.optString("episodeTitle"),
                            posterUrl = o.optString("posterUrl"),
                            playbackUrl = o.optString("playbackUrl"),
                            positionMs = o.optLong("positionMs", 0L),
                            durationMs = o.optLong("durationMs", 0L),
                            completed = o.optBoolean("completed", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun upsert(item: MediaPlaybackProgress) {
        val cleanId = item.progressId.ifBlank {
            if (item.episodeId.isNotBlank()) "${item.mediaId}__${item.episodeId}".take(128) else item.mediaId
        }
        val normalized = item.copy(id = cleanId, progressId = cleanId)
        val updated = (listOf(normalized) + _progress.value.filterNot { it.progressId == cleanId })
            .take(MAX_STORED_ITEMS)
        _progress.value = updated
        persist(updated)
    }

    fun remove(progressId: String) {
        val updated = _progress.value.filterNot { it.progressId == progressId }
        _progress.value = updated
        persist(updated)
    }

    fun clear() {
        _progress.value = emptyList()
        prefs?.edit()?.remove(KEY_PROGRESS_JSON)?.apply()
    }

    private fun persist(list: List<MediaPlaybackProgress>) {
        val targetPrefs = prefs ?: return
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("progressId", p.progressId)
                    put("mediaId", p.mediaId)
                    put("contentType", p.contentType)
                    put("episodeId", p.episodeId)
                    put("seasonNumber", p.seasonNumber)
                    put("episodeNumber", p.episodeNumber)
                    put("title", p.title)
                    put("episodeTitle", p.episodeTitle)
                    put("posterUrl", p.posterUrl)
                    put("playbackUrl", p.playbackUrl)
                    put("positionMs", p.positionMs)
                    put("durationMs", p.durationMs)
                    put("completed", p.completed)
                }
            )
        }
        targetPrefs.edit().putString(KEY_PROGRESS_JSON, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "vod_guest_progress_store"
        private const val KEY_PROGRESS_JSON = "progress_items_v1"
        private const val MAX_STORED_ITEMS = 40
    }
}
