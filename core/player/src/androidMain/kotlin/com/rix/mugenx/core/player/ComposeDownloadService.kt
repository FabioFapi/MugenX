package com.rix.mugenx.core.player

import android.app.Notification
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Scheduler
import androidx.media3.exoplayer.workmanager.WorkManagerScheduler
import com.rix.mugenx.core.resources.*
import org.koin.android.ext.android.inject

/**
 * Foreground service that runs downloads in the background, with a progress notification.
 * When downloads are waiting for the network, WorkManager starts the service again once it is
 * back, even if the app was closed.
 */

class ComposeDownloadService : DownloadService(
    DownloadNotifications.FOREGROUND_NOTIFICATION_ID,
    DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL,
    DownloadNotifications.CHANNEL_ID,
    R.string.downloads_channel_name,
    0,
) {
    private val repository: Media3DownloadRepository by inject()
    private val notifications: DownloadNotifications by inject()

    override fun getDownloadManager(): DownloadManager = repository.manager

    override fun getScheduler(): Scheduler = WorkManagerScheduler(this, WORK_NAME)

    override fun getForegroundNotification(downloads: MutableList<Download>, notMetRequirements: Int): Notification =
        notifications.helper.buildProgressNotification(
            this,
            android.R.drawable.stat_sys_download,
            notifications.openAppIntent(),
            null,
            downloads,
            notMetRequirements,
        )

    private companion object {
        const val WORK_NAME = "mugenx-downloads"
    }
}
