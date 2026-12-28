package com.rix.mugenx.core.database

import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.rix.mugenx.core.common.ioDispatcher

/**
 * Factories for the Room databases (with their migrations) and for every DAO; the personal ones follow
 * the active profile ([ProfileDatabases]). The platform gives the builder pointing at a database
 * file ([platformDatabaseModule]).
 */

object DatabaseModule {
    fun composeStreamDatabase(builder: RoomDatabase.Builder<MugenXDatabase>): MugenXDatabase =
        builder
            .addMigrations(MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16)
            .fallbackToDestructiveMigration(true)
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(ioDispatcher)
            .build()

    fun providerStateDao(database: MugenXDatabase): ProviderStateDao = database.providerStateDao()

    fun watchlistDao(databases: ProfileDatabases): WatchlistDao = ProfileWatchlistDao(databases)

    fun playbackProgressDao(databases: ProfileDatabases): PlaybackProgressDao = ProfilePlaybackProgressDao(databases)

    fun extensionRepositoryDao(database: MugenXDatabase): ExtensionRepositoryDao = database.extensionRepositoryDao()

    fun installedPluginDao(database: MugenXDatabase): InstalledPluginDao = database.installedPluginDao()

    fun searchHistoryDao(databases: ProfileDatabases): SearchHistoryDao = ProfileSearchHistoryDao(databases)

    fun recentSearchItemDao(databases: ProfileDatabases): RecentSearchItemDao = ProfileRecentSearchItemDao(databases)
    fun libraryCategoryDao(databases: ProfileDatabases): LibraryCategoryDao = ProfileLibraryCategoryDao(databases)
    fun titleUpdateDao(databases: ProfileDatabases): TitleUpdateDao = ProfileTitleUpdateDao(databases)
    fun releaseReminderDao(databases: ProfileDatabases): ReleaseReminderDao = ProfileReleaseReminderDao(databases)
    fun watchActivityDao(databases: ProfileDatabases): WatchActivityDao = ProfileWatchActivityDao(databases)
    fun tmdbMatchDao(database: MugenXDatabase): TmdbMatchDao = database.tmdbMatchDao()
    fun tmdbResponseDao(database: MugenXDatabase): TmdbResponseDao = database.tmdbResponseDao()
}
