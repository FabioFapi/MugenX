package com.rix.mugenx.core.sync

import com.rix.mugenx.core.network.PreferenceStoreFactory
import com.rix.mugenx.core.sync.tv.TvSignIn
import org.koin.dsl.bind
import org.koin.dsl.module

/** Koin module of the cloud sync (Supabase). The app provides [SyncConfig] (project of its build). */
val syncModule = module {
    single { SupabaseApi(get()) }
    single { SyncAccountStore(get<PreferenceStoreFactory>().create(SYNC_STORE_NAME), get()) }
    single { SyncAdapters(get(), get(), get(), get(), get(), get(), get(), get(), get()) } bind SyncAdapterSource::class
    single { SyncManager(get(), get(), get(), get()) }
    single { TvSignIn(get()) }
}
