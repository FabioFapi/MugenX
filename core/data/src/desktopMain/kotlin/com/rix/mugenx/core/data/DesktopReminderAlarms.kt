package com.rix.mugenx.core.data

import com.rix.mugenx.core.common.AppLog
import com.rix.mugenx.core.common.currentTimeMillis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Release reminders on desktop: a coroutine timer per reminder while the app runs. Timers do not
 * survive a restart: [ReleaseReminderRepository.restore] at start-up schedules them again and
 * notifies the ones missed while the app was closed.
 */
class CoroutineReminderAlarms : ReminderAlarms, KoinComponent {
    private val reminders: ReleaseReminderRepository by inject()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val timers = mutableMapOf<ReminderKey, Job>()

    @Synchronized
    override fun schedule(key: ReminderKey, atEpochMillis: Long) {
        timers.remove(key)?.cancel()
        timers[key] = scope.launch {
            delay((atEpochMillis - currentTimeMillis()).coerceAtLeast(0L))
            runCatching { reminders.fire(key) }.onFailure { AppLog.w(TAG, "reminder failed", it) }
            synchronized(this@CoroutineReminderAlarms) { timers.remove(key) }
        }
    }

    @Synchronized
    override fun cancel(key: ReminderKey) {
        timers.remove(key)?.cancel()
    }

    private companion object {
        const val TAG = "ReminderAlarms"
    }
}
