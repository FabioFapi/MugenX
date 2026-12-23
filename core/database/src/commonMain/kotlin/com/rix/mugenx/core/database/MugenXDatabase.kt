package com.rix.mugenx.core.database

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor

/**
 * Room database of the app with all its entities and DAOs. The constructor object is generated
 * by Room's KSP processor for each platform.
 */

@Database(
    entities = [
        ProviderStateEntity::class,
        WatchlistEntity::class,
        PlaybackProgressEntity::class,
        ExtensionRepositoryEntity::class,
        InstalledPluginEntity::class,
        SearchHistoryEntity::class,
        RecentSearchItemEntity::class,
        LibraryCategoryEntity::class,
        WatchlistCategoryEntity::class,
        TitleUpdateEntity::class,
        ReleaseReminderEntity::class,
        WatchActivityEntity::class,
        TmdbMatchEntity::class,
        TmdbResponseEntity::class,
    ],
    version = 15,
    exportSchema = false,
)
@ConstructedBy(MugenXDatabaseConstructor::class)
abstract class MugenXDatabase : RoomDatabase() {
    abstract fun providerStateDao(): ProviderStateDao
    abstract fun watchlistDao(): WatchlistDao
    abstract fun playbackProgressDao(): PlaybackProgressDao
    abstract fun extensionRepositoryDao(): ExtensionRepositoryDao
    abstract fun installedPluginDao(): InstalledPluginDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun recentSearchItemDao(): RecentSearchItemDao
    abstract fun libraryCategoryDao(): LibraryCategoryDao
    abstract fun titleUpdateDao(): TitleUpdateDao
    abstract fun releaseReminderDao(): ReleaseReminderDao
    abstract fun watchActivityDao(): WatchActivityDao
    abstract fun tmdbMatchDao(): TmdbMatchDao
    abstract fun tmdbResponseDao(): TmdbResponseDao
    abstract fun profileDataDao(): ProfileDataDao
}

@Suppress("KotlinNoActualForExpect")
expect object MugenXDatabaseConstructor : RoomDatabaseConstructor<MugenXDatabase> {
    override fun initialize(): MugenXDatabase
}

const val DATABASE_FILE_NAME = "composestream.db"
