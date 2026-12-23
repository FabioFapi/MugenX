package com.rix.mugenx.core.data

import com.rix.mugenx.core.data.backup.BackupFolderAccess
import com.rix.mugenx.core.data.backup.SafBackupFolderAccess
import com.rix.mugenx.core.data.update.AppInstaller
import com.rix.mugenx.core.data.update.PackageInstallerAppInstaller
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.bind
import org.koin.dsl.module

actual val platformDataModule: Module = module {
    single<PluginLoader> { AndroidPluginLoader(androidContext(), get(), get(), get(), get(), get()) }
    single { WorkManagerScheduler(androidContext()) } bind BackgroundScheduler::class
    single<AppNotifier> { AndroidNotifier(androidContext()) }
    single<ReminderAlarms> { WorkManagerReminderAlarms(androidContext()) }
    single<BackupFolderAccess> { SafBackupFolderAccess(androidContext()) }
    single<AppInstaller> { PackageInstallerAppInstaller(androidContext()) }
}
