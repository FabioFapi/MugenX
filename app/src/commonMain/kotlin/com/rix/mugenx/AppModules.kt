package com.rix.mugenx

import com.rix.mugenx.core.data.dataModule
import com.rix.mugenx.core.data.myanimelist.MyAnimeListConfig
import com.rix.mugenx.core.data.simkl.SimklConfig
import com.rix.mugenx.core.data.tmdb.TmdbConfig
import com.rix.mugenx.core.data.update.UpdateConfig
import com.rix.mugenx.core.network.networkModule
import com.rix.mugenx.core.player.playerModule
import com.rix.mugenx.core.watchparty.WatchPartyConfig
import com.rix.mugenx.core.watchparty.watchPartyModule
import com.rix.mugenx.core.sync.SyncConfig
import com.rix.mugenx.core.sync.syncModule
import com.rix.mugenx.feature.calendar.calendarFeatureModule
import com.rix.mugenx.feature.details.detailsFeatureModule
import com.rix.mugenx.feature.downloads.downloadsFeatureModule
import com.rix.mugenx.feature.home.homeFeatureModule
import com.rix.mugenx.feature.library.libraryFeatureModule
import com.rix.mugenx.feature.person.personFeatureModule
import com.rix.mugenx.feature.search.searchFeatureModule
import com.rix.mugenx.feature.profiles.profilesFeatureModule
import com.rix.mugenx.feature.settings.settingsFeatureModule
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/**
 * Every Koin module of the app (infrastructure, data, player, features), shared by the Android
 * and desktop apps. Each app adds its platform setup (Android context, desktop paths), the
 * [UpdateConfig] of its build, the rooms Worker address ([WatchPartyConfig]) and the Supabase
 * project of the build ([SyncConfig], empty when not configured) and the TMDB key for metadata,
 * ratings and reviews ([TmdbConfig], empty shows the providers' own data) and the MyAnimeList client id
 * ([MyAnimeListConfig], empty hides MyAnimeList) and the Simkl one ([SimklConfig]).
 */
fun appModules(
    updateConfig: UpdateConfig,
    watchPartyConfig: WatchPartyConfig,
    syncConfig: SyncConfig = SyncConfig(),
    tmdbConfig: TmdbConfig = TmdbConfig(),
    myAnimeListConfig: MyAnimeListConfig = MyAnimeListConfig(),
    simklConfig: SimklConfig = SimklConfig(),
): List<Module> = listOf(
    networkModule,
    dataModule,
    playerModule,
    watchPartyModule,
    syncModule,
    homeFeatureModule,
    searchFeatureModule,
    detailsFeatureModule,
    personFeatureModule,
    libraryFeatureModule,
    calendarFeatureModule,
    downloadsFeatureModule,
    settingsFeatureModule,
    profilesFeatureModule,
    module {
        viewModelOf(::AppRootViewModel)
        single { updateConfig }
        single { watchPartyConfig }
        single { syncConfig }
        single { tmdbConfig }
        single { myAnimeListConfig }
        single { simklConfig }
    },
)
