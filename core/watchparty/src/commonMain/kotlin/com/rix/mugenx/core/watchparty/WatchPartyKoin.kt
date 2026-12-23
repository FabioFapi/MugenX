package com.rix.mugenx.core.watchparty

import com.rix.mugenx.core.network.PreferenceStoreFactory
import org.koin.dsl.module

/** Koin module of the watch party. The app provides [WatchPartyConfig] (rooms Worker address of its build). */
val watchPartyModule = module {
    single { WatchPartyPreferences(get<PreferenceStoreFactory>().create(WATCH_PARTY_STORE_NAME)) }
    single { WatchPartyController(get(), get(), get(), get(), get(), get()) }
}
