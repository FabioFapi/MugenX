package com.rix.mugenx.core.data.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import okio.Path
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Receives from the system the outcome of the PackageInstaller session started by
 * [PackageInstallerAppInstaller] and forwards it, including the confirmation screen the user must accept.
 */

class InstallResultReceiver : BroadcastReceiver(), KoinComponent {

    private val updates: UpdateManager by inject()

    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        val confirm: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_INTENT)
        }
        val appContext = context.applicationContext
        val outcome = when {
            status == PackageInstaller.STATUS_PENDING_USER_ACTION && confirm != null ->
                InstallOutcome.NeedsUserAction { appContext.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            status == PackageInstaller.STATUS_SUCCESS -> InstallOutcome.Success
            status == PackageInstaller.STATUS_FAILURE_ABORTED -> InstallOutcome.Aborted
            else -> InstallOutcome.Failure(message ?: status.toString())
        }
        updates.onInstallResult(outcome)
    }
}

class PackageInstallerAppInstaller(private val context: Context) : AppInstaller {
    override val supported: Boolean = true
    override val packageKey: String = UpdateInfo.ANDROID

    override fun install(packageFile: Path) {
        val apk = packageFile.toFile()
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite("mugenx.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val intent = Intent(context, InstallResultReceiver::class.java).setPackage(context.packageName)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
            val pending = PendingIntent.getBroadcast(context, sessionId, intent, flags)
            session.commit(pending.intentSender)
        }
    }
}
