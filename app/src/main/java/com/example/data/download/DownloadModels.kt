package com.example.data.download

import androidx.annotation.Keep
import com.example.data.model.EntertainmentContentType

enum class DownloadStatus(val value: String, val label: String) {
    PENDING("pending", "Queued"),
    DOWNLOADING("downloading", "Downloading"),
    PAUSED("paused", "Paused"),
    COMPLETED("completed", "Downloaded"),
    FAILED("failed", "Download Failed"),
    CANCELLED("cancelled", "Cancelled");

    val isActive: Boolean get() = this == PENDING || this == DOWNLOADING
    val isDone: Boolean get() = this == COMPLETED

    companion object {
        fun fromRaw(raw: String?): DownloadStatus =
            entries.firstOrNull { it.value.equals(raw?.trim(), ignoreCase = true) } ?: PENDING
    }
}

@Keep
data class OfflineDownloadItem(
    val id: String,
    val mediaId: String,
    val episodeId: String = "",
    val title: String,
    val displaySubtitle: String = "",
    val posterUrl: String = "",
    val contentType: String = EntertainmentContentType.MOVIE.value,
    val downloadUrl: String,
    val localFilePath: String = "",
    val totalBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val status: DownloadStatus = DownloadStatus.PENDING,
    val speedBytesPerSec: Long = 0L,
    val qualityLabel: String = "1080p FHD",
    val errorMessage: String? = null,
    val createdAtMs: Long = System.currentTimeMillis()
) {
    val progressFraction: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f

    val progressPercent: Int
        get() = (progressFraction * 100f).toInt()

    val formattedDownloadedSize: String
        get() = formatBytes(downloadedBytes)

    val formattedTotalSize: String
        get() = if (totalBytes > 0L) formatBytes(totalBytes) else "Unknown size"

    val formattedSpeed: String
        get() = if (speedBytesPerSec > 0L) "${formatBytes(speedBytesPerSec)}/s" else ""

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "0 B"
            val kb = bytes / 1024.0
            val mb = kb / 1024.0
            val gb = mb / 1024.0
            return when {
                gb >= 1.0 -> "%.2f GB".format(gb)
                mb >= 1.0 -> "%.1f MB".format(mb)
                kb >= 1.0 -> "%.0f KB".format(kb)
                else -> "$bytes B"
            }
        }
    }
}

data class StorageInfo(
    val freeSpaceBytes: Long = 0L,
    val totalSpaceBytes: Long = 0L,
    val appUsedBytes: Long = 0L
) {
    val freeSpaceFormatted: String get() = OfflineDownloadItem.formatBytes(freeSpaceBytes)
    val totalSpaceFormatted: String get() = OfflineDownloadItem.formatBytes(totalSpaceBytes)
    val appUsedFormatted: String get() = OfflineDownloadItem.formatBytes(appUsedBytes)
    val usedFraction: Float
        get() = if (totalSpaceBytes > 0L) {
            ((totalSpaceBytes - freeSpaceBytes).toFloat() / totalSpaceBytes.toFloat()).coerceIn(0f, 1f)
        } else 0f
}

data class OfflineDownloadSettings(
    val wifiOnly: Boolean = true,
    val maxConcurrentDownloads: Int = 2,
    val preferredQuality: String = "1080p FHD"
)
