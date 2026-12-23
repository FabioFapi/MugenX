package com.rix.mugenx.core.player

import android.app.PendingIntent
import android.content.Context
import androidx.media3.common.util.NotificationUtil
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import com.rix.mugenx.core.resources.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

/**
 * Download notifications: the progress notification of [ComposeDownloadService] and one
 * notification per download when it completes or fails. Tapping them opens the app.
 */

class DownloadNotifications(private val context: Context) {

    val helper = DownloadNotificationHelper(context, CHANNEL_ID)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    init {
        NotificationUtil.createNotificationChannel(
            context,
            CHANNEL_ID,
            R.string.downloads_channel_name,
            0,
            NotificationUtil.IMPORTANCE_LOW,
        )
    }

    fun openAppIntent(): PendingIntent? {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        return PendingIntent.getActivity(context, 0, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun onDownloadChanged(download: Download) {
        if (download.state != Download.STATE_COMPLETED && download.state != Download.STATE_FAILED) return
        scope.launch { showTerminal(download) }
    }

    private suspend fun showTerminal(download: Download) {
        val title = DownloadMetadata.decode(download.request.data)?.title ?: download.request.id
        val notification = when (download.state) {
            Download.STATE_COMPLETED -> helper.buildDownloadCompletedNotification(
                context,
                android.R.drawable.stat_sys_download_done,
                openAppIntent(),
                getString(Res.string.downloads_notification_completed, title),
            )
            Download.STATE_FAILED -> helper.buildDownloadFailedNotification(
                context,
                android.R.drawable.stat_notify_error,
                openAppIntent(),
                getString(Res.string.downloads_notification_failed, title),
            )
            else -> return
        }
        NotificationUtil.setNotification(context, notificationId(download.request.id), notification)
    }

    fun cancel(id: String) = NotificationUtil.setNotification(context, notificationId(id), null)

    private fun notificationId(downloadId: String) = TERMINAL_NOTIFICATION_BASE + (downloadId.hashCode() and 0xFFFF)

    companion object {
        const val CHANNEL_ID = "downloads"
        const val FOREGROUND_NOTIFICATION_ID = 4100
        private const val TERMINAL_NOTIFICATION_BASE = 5000
    }
}
