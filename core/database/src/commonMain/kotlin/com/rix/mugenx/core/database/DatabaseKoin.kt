package com.rix.mugenx.core.database

import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * Koin module providing the Room databases and their DAOs. The app provides the [ActiveProfileSource].
 */

val databaseModule = module {
    includes(platformDatabaseModule)
    single { DatabaseModule.composeStreamDatabase(get<DatabaseBuilderFactory>().create(DATABASE_FILE_NAME)) }
    single {
        val builders: DatabaseBuilderFactory = get()
        ProfileDatabases(get(), get()) { DatabaseModule.composeStreamDatabase(builders.create(it)) }
    }
    single { DatabaseModule.providerStateDao(get()) }
    single { DatabaseModule.watchlistDao(get()) }
    single { DatabaseModule.playbackProgressDao(get()) }
    single { DatabaseModule.extensionRepositoryDao(get()) }
    single { DatabaseModule.installedPluginDao(get()) }
    single { DatabaseModule.searchHistoryDao(get()) }
    single { DatabaseModule.recentSearchItemDao(get()) }
    single { DatabaseModule.libraryCategoryDao(get()) }
    single { DatabaseModule.titleUpdateDao(get()) }
    single { DatabaseModule.releaseReminderDao(get()) }
    single { DatabaseModule.watchActivityDao(get()) }
    single { DatabaseModule.tmdbMatchDao(get()) }
    single { DatabaseModule.tmdbResponseDao(get()) }
}

expect val platformDatabaseModule: Module
