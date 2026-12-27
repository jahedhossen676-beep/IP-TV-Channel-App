package com.example.data.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Environment
import android.os.StatFs
import android.util.Log
import com.example.data.network.BulkCatalogParser
import com.example.data.network.applySafeNetworkPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.util.concurrent.TimeUnit

class OfflineDownloadManager private constructor(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _downloads = MutableStateFlow<List<OfflineDownloadItem>>(emptyList())
    val downloads: StateFlow<List<OfflineDownloadItem>> = _downloads.asStateFlow()

    private val _storageInfo = MutableStateFlow(StorageInfo())
    val storageInfo: StateFlow<StorageInfo> = _storageInfo.asStateFlow()

    private val _settings = MutableStateFlow(
        OfflineDownloadSettings(
            wifiOnly = prefs.getBoolean(KEY_WIFI_ONLY, true),
            preferredQuality = prefs.getString(KEY_QUALITY, "1080p FHD") ?: "1080p FHD"
        )
    )
    val settings: StateFlow<OfflineDownloadSettings> = _settings.asStateFlow()

    private val activeJobs = mutableMapOf<String, Job>()

    private val downloadHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .applySafeNetworkPolicy(requireHttps = false)
            .build()
    }

    init {
        loadPersistedDownloads()
        updateStorageStats()
    }

    private fun getDownloadDir(): File {
        val external = appContext.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
        val dir = external ?: File(appContext.filesDir, "downloads")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun updateStorageStats() {
        try {
            val dir = getDownloadDir()
            val stat = StatFs(dir.path)
            val blockSize = stat.blockSizeLong
            val totalBlocks = stat.blockCountLong
            val availableBlocks = stat.availableBlocksLong

            val totalBytes = totalBlocks * blockSize
            val freeBytes = availableBlocks * blockSize

            var appUsed = 0L
            dir.listFiles()?.forEach { file ->
                if (file.isFile) appUsed += file.length()
            }

            _storageInfo.value = StorageInfo(
                freeSpaceBytes = freeBytes,
                totalSpaceBytes = totalBytes,
                appUsedBytes = appUsed
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read storage stats", e)
        }
    }

    fun setWifiOnly(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WIFI_ONLY, enabled).apply()
        _settings.update { it.copy(wifiOnly = enabled) }
    }

    fun setPreferredQuality(quality: String) {
        prefs.edit().putString(KEY_QUALITY, quality).apply()
        _settings.update { it.copy(preferredQuality = quality) }
    }

    fun getDownload(mediaId: String, episodeId: String = ""): OfflineDownloadItem? {
        val targetId = buildDownloadId(mediaId, episodeId)
        return _downloads.value.firstOrNull { it.id == targetId }
    }

    fun isWifiConnected(): Boolean {
        return runCatching {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching true
            val network = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        }.getOrDefault(false)
    }

    fun enqueueDownload(
        mediaId: String,
        episodeId: String = "",
        title: String,
        displaySubtitle: String = "",
        posterUrl: String = "",
        contentType: String,
        downloadUrl: String,
        quality: String = _settings.value.preferredQuality,
        downloadAllowed: Boolean = true,
        drmProtected: Boolean = false
    ): OfflineDownloadItem {
        val id = buildDownloadId(mediaId, episodeId)
        val existing = _downloads.value.firstOrNull { it.id == id }
        if (existing != null && (existing.status == DownloadStatus.COMPLETED || existing.status == DownloadStatus.DOWNLOADING)) {
            return existing
        }

        val isUrlSafe = BulkCatalogParser.isSafeHttpUrl(downloadUrl.trim())
        if (!downloadAllowed || drmProtected || downloadUrl.isBlank() || !isUrlSafe) {
            val reason = when {
                drmProtected -> "DRM-protected streams cannot be downloaded offline"
                !downloadAllowed -> "Provider does not permit offline downloads for this title"
                downloadUrl.isBlank() -> "No authorized downloadable source URL available"
                else -> "Blocked unsafe or private download URL"
            }
            val blockedItem = OfflineDownloadItem(
                id = id,
                mediaId = mediaId,
                episodeId = episodeId,
                title = title,
                displaySubtitle = displaySubtitle,
                posterUrl = posterUrl,
                contentType = contentType,
                downloadUrl = downloadUrl,
                localFilePath = "",
                totalBytes = 0L,
                downloadedBytes = 0L,
                status = DownloadStatus.FAILED,
                qualityLabel = quality,
                errorMessage = reason,
                createdAtMs = System.currentTimeMillis()
            )
            _downloads.update { list -> list.filterNot { it.id == id } + blockedItem }
            return blockedItem
        }

        val ext = if (downloadUrl.contains(".mp4", ignoreCase = true)) ".mp4" else ".bin"
        val fileName = "${id}${ext}"
        val targetFile = File(getDownloadDir(), fileName)

        val item = OfflineDownloadItem(
            id = id,
            mediaId = mediaId,
            episodeId = episodeId,
            title = title,
            displaySubtitle = displaySubtitle,
            posterUrl = posterUrl,
            contentType = contentType,
            downloadUrl = downloadUrl,
            localFilePath = targetFile.absolutePath,
            totalBytes = 0L,
            downloadedBytes = if (targetFile.exists()) targetFile.length() else 0L,
            status = DownloadStatus.PENDING,
            qualityLabel = quality,
            createdAtMs = System.currentTimeMillis()
        )

        _downloads.update { list ->
            list.filterNot { it.id == id } + item
        }
        persistDownloads()
        startDownloadJob(item)
        return item
    }

    fun pauseDownload(id: String) {
        activeJobs[id]?.cancel()
        activeJobs.remove(id)
        _downloads.update { list ->
            list.map { if (it.id == id) it.copy(status = DownloadStatus.PAUSED, speedBytesPerSec = 0L) else it }
        }
        persistDownloads()
    }

    fun resumeDownload(id: String) {
        val item = _downloads.value.firstOrNull { it.id == id } ?: return
        if (item.status == DownloadStatus.COMPLETED) return
        startDownloadJob(item)
    }

    fun cancelDownload(id: String) {
        activeJobs[id]?.cancel()
        activeJobs.remove(id)
        val item = _downloads.value.firstOrNull { it.id == id }
        if (item != null) {
            val file = File(item.localFilePath)
            if (file.exists()) file.delete()
        }
        _downloads.update { list -> list.filterNot { it.id == id } }
        persistDownloads()
        updateStorageStats()
    }

    fun deleteDownload(id: String) {
        cancelDownload(id)
    }

    private fun startDownloadJob(item: OfflineDownloadItem) {
        activeJobs[item.id]?.cancel()
        val job = scope.launch {
            try {
                if (_settings.value.wifiOnly && !isWifiConnected()) {
                    _downloads.update { list ->
                        list.map {
                            if (it.id == item.id) {
                                it.copy(
                                    status = DownloadStatus.PAUSED,
                                    speedBytesPerSec = 0L,
                                    errorMessage = "Waiting for Wi-Fi (Wi-Fi Only mode enabled)"
                                )
                            } else it
                        }
                    }
                    persistDownloads()
                    return@launch
                }

                _downloads.update { list ->
                    list.map { if (it.id == item.id) it.copy(status = DownloadStatus.DOWNLOADING, errorMessage = null) else it }
                }

                val cleanUrl = item.downloadUrl.trim()
                if (!BulkCatalogParser.isSafeHttpUrl(cleanUrl)) {
                    throw IllegalStateException("Blocked unsafe or private download URL")
                }

                val targetFile = File(item.localFilePath)
                var existingBytes = if (targetFile.exists()) targetFile.length() else 0L

                val requestBuilder = Request.Builder()
                    .url(cleanUrl)
                    .header("User-Agent", "IPTVChannelAndroid/1.0")
                if (existingBytes > 0L) {
                    requestBuilder.header("Range", "bytes=$existingBytes-")
                }

                downloadHttpClient.newCall(requestBuilder.build()).execute().use { response ->
                    val responseCode = response.code
                    val body = response.body
                    val bodyLen = body?.contentLength()?.coerceAtLeast(0L) ?: 0L
                    val appendMode: Boolean
                    val contentLength: Long

                    if (responseCode == HttpURLConnection.HTTP_PARTIAL) {
                        appendMode = true
                        contentLength = existingBytes + bodyLen
                    } else if (responseCode == HttpURLConnection.HTTP_OK) {
                        appendMode = false
                        existingBytes = 0L
                        contentLength = bodyLen
                    } else {
                        throw IllegalStateException("HTTP $responseCode from streaming server")
                    }

                    if (body == null) {
                        throw IllegalStateException("Empty response body from streaming server")
                    }

                    _downloads.update { list ->
                        list.map { if (it.id == item.id) it.copy(totalBytes = contentLength, downloadedBytes = existingBytes) else it }
                    }

                    var inputStream: InputStream? = null
                    var outputStream: FileOutputStream? = null

                    try {
                        inputStream = body.byteStream()
                        outputStream = FileOutputStream(targetFile, appendMode)
                        val buffer = ByteArray(16384)
                        var bytesRead: Int
                        var totalDownloaded = existingBytes
                        var lastSpeedCalcTime = System.currentTimeMillis()
                        var bytesSinceSpeedCalc = 0L

                        while (isActive) {
                            bytesRead = inputStream.read(buffer)
                            if (bytesRead == -1) break
                            outputStream.write(buffer, 0, bytesRead)
                            totalDownloaded += bytesRead
                            bytesSinceSpeedCalc += bytesRead

                            val now = System.currentTimeMillis()
                            val diff = now - lastSpeedCalcTime
                            if (diff >= 500L) {
                                val speed = (bytesSinceSpeedCalc * 1000L) / diff
                                lastSpeedCalcTime = now
                                bytesSinceSpeedCalc = 0L

                                _downloads.update { list ->
                                    list.map {
                                        if (it.id == item.id) {
                                            it.copy(
                                                downloadedBytes = totalDownloaded,
                                                speedBytesPerSec = speed,
                                                status = DownloadStatus.DOWNLOADING
                                            )
                                        } else it
                                    }
                                }
                            }
                        }

                        if (isActive) {
                            outputStream.flush()
                            _downloads.update { list ->
                                list.map {
                                    if (it.id == item.id) {
                                        it.copy(
                                            status = DownloadStatus.COMPLETED,
                                            downloadedBytes = totalDownloaded,
                                            totalBytes = if (contentLength > 0L) contentLength else totalDownloaded,
                                            speedBytesPerSec = 0L
                                        )
                                    } else it
                                }
                            }
                            persistDownloads()
                            updateStorageStats()
                        }
                    } finally {
                        try { inputStream?.close() } catch (_: Exception) {}
                        try { outputStream?.close() } catch (_: Exception) {}
                    }
                }

            } catch (e: CancellationException) {
                // User paused or cancelled
                _downloads.update { list ->
                    list.map { if (it.id == item.id && it.status == DownloadStatus.DOWNLOADING) it.copy(speedBytesPerSec = 0L) else it }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Download failed for ${item.id}", e)
                _downloads.update { list ->
                    list.map {
                        if (it.id == item.id) {
                            it.copy(
                                status = DownloadStatus.FAILED,
                                speedBytesPerSec = 0L,
                                errorMessage = e.localizedMessage ?: "Network or source stream error"
                            )
                        } else it
                    }
                }
                persistDownloads()
            } finally {
                activeJobs.remove(item.id)
            }
        }
        activeJobs[item.id] = job
    }

    private fun persistDownloads() {
        try {
            val array = JSONArray()
            _downloads.value.forEach { item ->
                val obj = JSONObject().apply {
                    put("id", item.id)
                    put("mediaId", item.mediaId)
                    put("episodeId", item.episodeId)
                    put("title", item.title)
                    put("displaySubtitle", item.displaySubtitle)
                    put("posterUrl", item.posterUrl)
                    put("contentType", item.contentType)
                    put("downloadUrl", item.downloadUrl)
                    put("localFilePath", item.localFilePath)
                    put("totalBytes", item.totalBytes)
                    put("downloadedBytes", item.downloadedBytes)
                    put("status", if (item.status == DownloadStatus.DOWNLOADING) DownloadStatus.PAUSED.value else item.status.value)
                    put("qualityLabel", item.qualityLabel)
                    put("createdAtMs", item.createdAtMs)
                }
                array.put(obj)
            }
            prefs.edit().putString(KEY_ITEMS_JSON, array.toString()).apply()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to persist downloads", e)
        }
    }

    private fun loadPersistedDownloads() {
        val json = prefs.getString(KEY_ITEMS_JSON, null) ?: return
        try {
            val array = JSONArray(json)
            val list = mutableListOf<OfflineDownloadItem>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val rawStatus = obj.optString("status")
                val status = DownloadStatus.fromRaw(rawStatus)
                val localPath = obj.optString("localFilePath")
                val fileExists = File(localPath).exists()

                val finalStatus = if (status == DownloadStatus.COMPLETED && !fileExists) {
                    DownloadStatus.FAILED
                } else if (status == DownloadStatus.DOWNLOADING) {
                    DownloadStatus.PAUSED
                } else {
                    status
                }

                list.add(
                    OfflineDownloadItem(
                        id = obj.getString("id"),
                        mediaId = obj.getString("mediaId"),
                        episodeId = obj.optString("episodeId", ""),
                        title = obj.getString("title"),
                        displaySubtitle = obj.optString("displaySubtitle", ""),
                        posterUrl = obj.optString("posterUrl", ""),
                        contentType = obj.optString("contentType", "movie"),
                        downloadUrl = obj.getString("downloadUrl"),
                        localFilePath = localPath,
                        totalBytes = obj.optLong("totalBytes", 0L),
                        downloadedBytes = obj.optLong("downloadedBytes", 0L),
                        status = finalStatus,
                        qualityLabel = obj.optString("qualityLabel", "1080p FHD"),
                        createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis())
                    )
                )
            }
            _downloads.value = list
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load persisted downloads", e)
        }
    }

    companion object {
        private const val TAG = "OfflineDownloadMgr"
        private const val PREFS_NAME = "iptv_offline_downloads"
        private const val KEY_ITEMS_JSON = "saved_downloads_json"
        private const val KEY_WIFI_ONLY = "dl_wifi_only"
        private const val KEY_QUALITY = "dl_preferred_quality"

        @Volatile
        private var instance: OfflineDownloadManager? = null

        fun getInstance(context: Context): OfflineDownloadManager {
            return instance ?: synchronized(this) {
                instance ?: OfflineDownloadManager(context.applicationContext).also { instance = it }
            }
        }

        fun buildDownloadId(mediaId: String, episodeId: String = ""): String {
            return if (episodeId.isNotBlank()) "dl_${mediaId}_${episodeId}" else "dl_${mediaId}"
        }
    }
}
