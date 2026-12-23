package com.rix.mugenx.core.data.backup

import android.content.Context
import androidx.work.WorkerParameters
import com.rix.mugenx.core.data.BackgroundJob
import com.rix.mugenx.core.data.BackgroundJobWorker

/**
 * WorkManager job of the automatic backup: asks AutoBackupManager to write a backup into the
 * folder chosen by the user. A failure is recorded by the manager and retried later only a few
 * times, so a revoked folder permission does not loop forever.
 */
class AutoBackupWorker(context: Context, params: WorkerParameters) :
    BackgroundJobWorker(context, params, BackgroundJob.AUTO_BACKUP, maxRetries = 2)
