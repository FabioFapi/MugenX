package com.rix.mugenx.core.data

import com.rix.mugenx.core.data.backup.BackupFolderAccess
import com.rix.mugenx.core.data.update.AppInstaller
import com.rix.mugenx.core.data.update.UpdateConfig
import org.koin.core.module.Module
import org.koin.dsl.module

actual val platformDataModule: Module = module {
    single<PluginLoader> {
        DesktopPluginLoader(get(), get<UpdateConfig>().currentVersionName, get(), get(), get(), get())
    }
    single<BackgroundScheduler> { CoroutineScheduler() }
    single<AppNotifier> { TrayNotifier() }
    single<ReminderAlarms> { CoroutineReminderAlarms() }
    single<BackupFolderAccess> { DirectoryBackupFolderAccess() }
    single<AppInstaller> { DesktopAppInstaller() }
}
