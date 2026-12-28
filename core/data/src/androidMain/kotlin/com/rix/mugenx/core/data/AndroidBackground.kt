package com.rix.mugenx.core.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.rix.mugenx.core.data.backup.AutoBackupWorker
import java.util.concurrent.TimeUnit
import org.jetbrains.compose.resources.getString
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * WorkManager scheduler. Each job keeps its own worker class (same names as before the
 * multiplatform migration) so the periodic work already scheduled on existing installs still runs.
 */
class WorkManagerScheduler(private val context: Context) : BackgroundScheduler {

    private val workManager get() = WorkManager.getInstance(context)

    private fun BackgroundJob.workerClass(): Class<out ListenableWorker> = when (this) {
        BackgroundJob.PLUGIN_UPDATE -> PluginUpdateWorker::class.java
        BackgroundJob.TITLE_UPDATE -> TitleUpdateWorker::class.java
        BackgroundJob.AUTO_BACKUP -> AutoBackupWorker::class.java
        BackgroundJob.UPCOMING_RELEASES -> UpcomingReleasesWorker::class.java
    }

    private fun JobConstraints.toWork(): Constraints = Constraints.Builder()
        .apply { if (requiresNetwork) setRequiredNetworkType(NetworkType.CONNECTED) }
        .setRequiresBatteryNotLow(requiresBatteryNotLow)
        .build()

    override fun schedulePeriodic(job: BackgroundJob, intervalHours: Long, constraints: JobConstraints, replace: Boolean) {
        val request = PeriodicWorkRequest.Builder(job.workerClass(), intervalHours, TimeUnit.HOURS)
            .setConstraints(constraints.toWork())
            .build()
        val policy = if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP
        workManager.enqueueUniquePeriodicWork(job.uniqueName, policy, request)
    }

    override fun cancel(job: BackgroundJob) {
        workManager.cancelUniqueWork(job.uniqueName)
    }

    override fun runOnce(job: BackgroundJob, constraints: JobConstraints) {
        val request = OneTimeWorkRequest.Builder(job.workerClass()).setConstraints(constraints.toWork()).build()
        workManager.enqueueUniqueWork("${job.uniqueName}_now", ExistingWorkPolicy.REPLACE, request)
    }
}

abstract class BackgroundJobWorker(
    context: Context,
    params: WorkerParameters,
    private val job: BackgroundJob,
    private val maxRetries: Int = 0,
) : CoroutineWorker(context, params), KoinComponent {
    private val runner: BackgroundJobRunner by inject()

    override suspend fun doWork(): Result = when {
        runner.run(job) -> Result.success()
        runAttemptCount < maxRetries -> Result.retry()
        else -> Result.failure()
    }
}

class PluginUpdateWorker(context: Context, params: WorkerParameters) :
    BackgroundJobWorker(context, params, BackgroundJob.PLUGIN_UPDATE)

class TitleUpdateWorker(context: Context, params: WorkerParameters) :
    BackgroundJobWorker(context, params, BackgroundJob.TITLE_UPDATE)

class UpcomingReleasesWorker(context: Context, params: WorkerParameters) :
    BackgroundJobWorker(context, params, BackgroundJob.UPCOMING_RELEASES)

class AndroidNotifier(private val context: Context) : AppNotifier {
    override suspend fun notify(channel: NotificationChannelKind, id: Int, title: String, text: String, bigText: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val importance = if (channel.important) NotificationManager.IMPORTANCE_DEFAULT else NotificationManager.IMPORTANCE_LOW
            val androidChannel = NotificationChannel(channel.id, getString(channel.nameRes), importance)
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(androidChannel)
        }
        val openApp = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        val icon = when (channel) {
            NotificationChannelKind.PLUGIN_UPDATES -> android.R.drawable.stat_sys_download_done
            NotificationChannelKind.TITLE_UPDATES -> android.R.drawable.ic_media_play
            NotificationChannelKind.RELEASE_REMINDERS -> android.R.drawable.ic_popup_reminder
        }
        val notification = NotificationCompat.Builder(context, channel.id)
            .setSmallIcon(icon)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(id, notification)
    }
}
