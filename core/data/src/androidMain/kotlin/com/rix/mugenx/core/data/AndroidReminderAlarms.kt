package com.rix.mugenx.core.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.rix.mugenx.core.common.currentTimeMillis
import java.util.concurrent.TimeUnit
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Release reminders on Android: one WorkManager job per reminder, delayed until the airing time.
 * The work survives app restarts and reboots; WorkManager may run it a few minutes late, which is
 * fine for "the episode is out".
 */
class WorkManagerReminderAlarms(private val context: Context) : ReminderAlarms {
    private val workManager get() = WorkManager.getInstance(context)

    override fun schedule(key: ReminderKey, atEpochMillis: Long) {
        val delay = (atEpochMillis - currentTimeMillis()).coerceAtLeast(0L)
        val request = OneTimeWorkRequest.Builder(ReleaseReminderWorker::class.java)
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(ReleaseReminderWorker.KEY to key.id))
            .build()
        workManager.enqueueUniqueWork(workName(key), ExistingWorkPolicy.REPLACE, request)
    }

    override fun cancel(key: ReminderKey) {
        workManager.cancelUniqueWork(workName(key))
    }

    private fun workName(key: ReminderKey) = "release_reminder_${key.id.hashCode()}_${key.itemId.hashCode()}"
}

class ReleaseReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params), KoinComponent {
    private val reminders: ReleaseReminderRepository by inject()

    override suspend fun doWork(): Result {
        val key = inputData.getString(KEY)?.let(ReminderKey::parse) ?: return Result.failure()
        reminders.fire(key)
        return Result.success()
    }

    companion object {
        const val KEY = "reminder_key"
    }
}
