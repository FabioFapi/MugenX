package com.rix.mugenx.core.data

import org.jetbrains.compose.resources.StringResource
import com.rix.mugenx.core.resources.*

/**
 * Background work and notifications, implemented per platform: WorkManager and Android
 * notifications on Android; coroutine timers (while the app runs) and system tray messages on
 * desktop. What each job does lives in common code ([BackgroundJobRunner]).
 */

enum class BackgroundJob(val uniqueName: String) {
    PLUGIN_UPDATE("plugin_auto_update"),
    TITLE_UPDATE("title_update_check"),
    AUTO_BACKUP("auto_backup"),
    UPCOMING_RELEASES("upcoming_releases"),
}

data class JobConstraints(val requiresNetwork: Boolean = false, val requiresBatteryNotLow: Boolean = false)

interface BackgroundScheduler {
    fun schedulePeriodic(job: BackgroundJob, intervalHours: Long, constraints: JobConstraints, replace: Boolean = false)

    fun cancel(job: BackgroundJob)

    fun runOnce(job: BackgroundJob, constraints: JobConstraints)
}

enum class NotificationChannelKind(val id: String, val nameRes: StringResource, val important: Boolean) {
    PLUGIN_UPDATES("plugin_updates", Res.string.plugin_updates_channel_name, important = false),
    TITLE_UPDATES("title_updates", Res.string.updates_channel_name, important = true),
    RELEASE_REMINDERS("release_reminders", Res.string.reminder_channel_name, important = true),
}

interface AppNotifier {
    suspend fun notify(channel: NotificationChannelKind, id: Int, title: String, text: String, bigText: String = text)
}

class BackgroundJobRunner(
    private val pluginUpdates: PluginAutoUpdateJob,
    private val titleUpdates: TitleUpdateJob,
    private val upcomingReleases: UpcomingReleasesRepository,
    private val autoBackup: () -> com.rix.mugenx.core.data.backup.AutoBackupManager,
) {
    suspend fun run(job: BackgroundJob): Boolean = when (job) {
        BackgroundJob.PLUGIN_UPDATE -> pluginUpdates.run().let { true }
        BackgroundJob.TITLE_UPDATE -> titleUpdates.run().let { true }
        BackgroundJob.UPCOMING_RELEASES -> upcomingReleases.refresh().let { true }
        BackgroundJob.AUTO_BACKUP -> autoBackup().performBackup().isSuccess
    }
}
