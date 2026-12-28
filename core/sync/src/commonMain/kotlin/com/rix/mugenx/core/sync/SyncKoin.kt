package com.rix.mugenx.core.sync

import com.rix.mugenx.core.network.PreferenceStoreFactory
import com.rix.mugenx.core.sync.tv.TvSignIn
import org.koin.dsl.bind
import org.koin.dsl.module

/** Koin module of the cloud sync (Supabase, WebDAV or Google Drive). The app provides [SyncConfig] (project of its build). */
val syncModule = module {
    single { SupabaseApi(get()) }
    single { WebDavApi(get()) }
    single { GoogleDriveApi(get(), get<SyncConfig>().googleDrive) }
    single { SyncAccountStore(get<PreferenceStoreFactory>().create(SYNC_STORE_NAME), get()) }
    single { SyncAdapters(get(), get(), get(), get(), get(), get(), get(), get(), get()) } bind SyncAdapterSource::class
    single { SyncManager(get(), get(), get(), get(), get(), get()) }
    single { TvSignIn(get()) }
}
