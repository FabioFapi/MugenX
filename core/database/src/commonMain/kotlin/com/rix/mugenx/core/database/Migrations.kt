package com.rix.mugenx.core.database

import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/**
 * Room migrations. 5 to 6 adds the table of recent search items, 6 to 7 adds the installed
 * version of each plugin, 7 to 8 adds the series, version and episode label of a playback
 * position, 8 to 9 adds the flag hiding a title from "Continue watching", 15 to 16 adds
 * the adult mark of each plugin; the rest of the database
 * stays unchanged.
 */

val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `recent_search_items` (" +
                "`providerId` TEXT NOT NULL, `itemId` TEXT NOT NULL, `itemJson` TEXT NOT NULL, " +
                "`openedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`providerId`, `itemId`))",
        )
    }
}

val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `installed_plugin` ADD COLUMN `version` TEXT")
    }
}

val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(connection: SQLiteConnection) {
        listOf("seriesId", "seriesTitle", "seriesPosterUrl", "seriesBackdropUrl", "seriesType", "version", "episodeLabel")
            .forEach { connection.execSQL("ALTER TABLE `playback_progress` ADD COLUMN `$it` TEXT") }
    }
}

val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `playback_progress` ADD COLUMN `hiddenFromContinueWatching` INTEGER NOT NULL DEFAULT 0")
    }
}

val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `playback_progress` ADD COLUMN `hiddenFromHistory` INTEGER NOT NULL DEFAULT 0")
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `library_category` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `position` INTEGER NOT NULL)",
        )
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `watchlist_category` (" +
                "`providerId` TEXT NOT NULL, `itemId` TEXT NOT NULL, `categoryId` INTEGER NOT NULL, " +
                "PRIMARY KEY(`providerId`, `itemId`, `categoryId`))",
        )
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `title_update` (" +
                "`providerId` TEXT NOT NULL, `itemId` TEXT NOT NULL, `knownEpisodeCount` INTEGER NOT NULL, " +
                "`newEpisodeCount` INTEGER NOT NULL, `lastNewEpisodeLabel` TEXT, " +
                "`checkedAtEpochMillis` INTEGER NOT NULL, `foundAtEpochMillis` INTEGER NOT NULL, " +
                "PRIMARY KEY(`providerId`, `itemId`))",
        )
    }
}

val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `release_reminder` (" +
                "`providerId` TEXT NOT NULL, `itemId` TEXT NOT NULL, `episodeNumber` INTEGER NOT NULL, " +
                "`title` TEXT NOT NULL, `posterUrl` TEXT, `airingAtEpochMillis` INTEGER NOT NULL, " +
                "`createdAtEpochMillis` INTEGER NOT NULL, " +
                "PRIMARY KEY(`providerId`, `itemId`, `episodeNumber`))",
        )
    }
}

val MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `watch_activity` (" +
                "`day` INTEGER NOT NULL, `hour` INTEGER NOT NULL, `providerId` TEXT NOT NULL, " +
                "`titleId` TEXT NOT NULL, `title` TEXT NOT NULL, `watchedMs` INTEGER NOT NULL, " +
                "`updatedAtEpochMillis` INTEGER NOT NULL, " +
                "PRIMARY KEY(`day`, `hour`, `providerId`, `titleId`))",
        )
    }
}

val MIGRATION_12_13 = object : Migration(12, 13) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `tmdb_match` (" +
                "`providerId` TEXT NOT NULL, `itemId` TEXT NOT NULL, `kind` TEXT, `tmdbId` INTEGER, " +
                "`season` INTEGER, `manual` INTEGER NOT NULL, `title` TEXT, `posterUrl` TEXT, " +
                "`backdropUrl` TEXT, `year` INTEGER, `language` TEXT NOT NULL, " +
                "`checkedAtEpochMillis` INTEGER NOT NULL, " +
                "PRIMARY KEY(`providerId`, `itemId`))",
        )
    }
}

val MIGRATION_13_14 = object : Migration(13, 14) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `tmdb_response` (" +
                "`requestKey` TEXT NOT NULL, `body` TEXT, `size` INTEGER NOT NULL, " +
                "`savedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`requestKey`))",
        )
    }
}

val MIGRATION_14_15 = object : Migration(14, 15) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("DELETE FROM `tmdb_match` WHERE `manual` = 0")
    }
}

val MIGRATION_15_16 = object : Migration(15, 16) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `installed_plugin` ADD COLUMN `nsfw` INTEGER NOT NULL DEFAULT 0")
    }
}
