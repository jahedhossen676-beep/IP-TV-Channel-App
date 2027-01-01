package com.example.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.settings.AppUserSettings

data class UpdateNotificationPreferences(
    val updateCheckEnabled: Boolean = true,
    val downloadProgressEnabled: Boolean = true,
    val updateReadyEnabled: Boolean = true,
    val generalEnabled: Boolean = true,
    val soundEnabled: Boolean = false
)

object AppUpdateNotifier {

    const val CHANNEL_ID = "iptv_app_updates"
    const val NOTIFICATION_ID_PROGRESS = 4201
    const val NOTIFICATION_ID_READY = 4202
    const val NOTIFICATION_ID_ERROR = 4203

    const val EXTRA_UPDATE_ACTION = "com.example.update.EXTRA_UPDATE_ACTION"
    const val ACTION_INSTALL_READY_UPDATE = "install_ready_update"
    const val ACTION_RETRY_UPDATE_DOWNLOAD = "retry_update_download"

    @Volatile
    var notificationPrefs: UpdateNotificationPreferences = UpdateNotificationPreferences()
        private set

    fun updateNotificationPrefs(settings: AppUserSettings) {
        notificationPrefs = UpdateNotificationPreferences(
            updateCheckEnabled = settings.updateCheckNotificationEnabled,
            downloadProgressEnabled = settings.downloadProgressNotificationEnabled,
            updateReadyEnabled = settings.updateReadyNotificationEnabled,
            generalEnabled = settings.generalNotificationEnabled,
            soundEnabled = settings.notificationSoundEnabled
        )
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.update_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.update_channel_description)
            setShowBadge(true)
        }
        nm.createNotificationChannel(channel)
    }

    fun showDownloadProgress(
        context: Context,
        versionLabel: String,
        progressFraction: Float,
        downloadedBytes: Long,
        totalBytes: Long,
        statusText: String
    ) {
        if (!notificationPrefs.downloadProgressEnabled) return
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.cancel(NOTIFICATION_ID_ERROR)

        val determinate = progressFraction >= 0f && totalBytes > 0L
        val pct = if (determinate) (progressFraction * 100f).toInt().coerceIn(0, 100) else 0
        val safeStatus = AppUpdatePolicy.sanitizeUserFacingStatus(statusText)
            .ifBlank { "Downloading update..." }
        val sizeSummary = when {
            totalBytes > 0L -> "${formatMb(downloadedBytes)} / ${formatMb(totalBytes)} ($pct%)"
            downloadedBytes > 0L -> "${formatMb(downloadedBytes)} downloaded"
            else -> safeStatus
        }

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_PROGRESS,
            tapIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_system_update_notify)
            .setContentTitle("${context.getString(R.string.update_downloading_title)} • $versionLabel")
            .setContentText(sizeSummary)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setProgress(100, pct, !determinate)
            .setContentIntent(contentPendingIntent)
            .build()

        runCatching { nm.notify(NOTIFICATION_ID_PROGRESS, notification) }
    }

    fun showUpdateReady(
        context: Context,
        versionLabel: String,
        fileSizeBytes: Long,
        isMandatorySecurityOrForced: Boolean = false
    ) {
        if (!isMandatorySecurityOrForced && !notificationPrefs.updateReadyEnabled) return
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.cancel(NOTIFICATION_ID_PROGRESS)
        nm.cancel(NOTIFICATION_ID_ERROR)

        val installTapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_UPDATE_ACTION, ACTION_INSTALL_READY_UPDATE)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_READY,
            installTapIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val sizeText = if (fileSizeBytes > 0L) " (${formatMb(fileSizeBytes)})" else ""
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_system_update_notify)
            .setContentTitle("${context.getString(R.string.update_ready_title)} • $versionLabel$sizeText")
            .setContentText(context.getString(R.string.update_ready_tap_hint))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setSilent(!notificationPrefs.soundEnabled && !isMandatorySecurityOrForced)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .build()

        runCatching { nm.notify(NOTIFICATION_ID_READY, notification) }
    }

    fun showDownloadError(
        context: Context,
        versionLabel: String,
        message: String,
        isMandatorySecurityOrForced: Boolean = false
    ) {
        if (!isMandatorySecurityOrForced && !notificationPrefs.generalEnabled) return
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.cancel(NOTIFICATION_ID_PROGRESS)

        val retryIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_UPDATE_ACTION, ACTION_RETRY_UPDATE_DOWNLOAD)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_ERROR,
            retryIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val safeMessage = AppUpdatePolicy.sanitizeUserFacingError(message)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_system_update_notify)
            .setContentTitle("Update Download Paused • $versionLabel")
            .setContentText(safeMessage.take(120))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setSilent(!notificationPrefs.soundEnabled && !isMandatorySecurityOrForced)
            .setContentIntent(pendingIntent)
            .build()

        runCatching { nm.notify(NOTIFICATION_ID_ERROR, notification) }
    }

    fun clearAll(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.cancel(NOTIFICATION_ID_PROGRESS)
        nm.cancel(NOTIFICATION_ID_READY)
        nm.cancel(NOTIFICATION_ID_ERROR)
    }

    private fun formatMb(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        return String.format(java.util.Locale.US, "%.1f MB", mb)
    }
}
