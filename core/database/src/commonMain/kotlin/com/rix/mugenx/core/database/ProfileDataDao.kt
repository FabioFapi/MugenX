package com.rix.mugenx.core.database

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction

/** Empties the personal tables of a profile. */
@Dao
interface ProfileDataDao {
    @Query("DELETE FROM watchlist")
    suspend fun clearWatchlist()

    @Query("DELETE FROM watchlist_category")
    suspend fun clearCategoryAssignments()

    @Query("DELETE FROM library_category")
    suspend fun clearCategories()

    @Query("DELETE FROM playback_progress")
    suspend fun clearProgress()

    @Query("DELETE FROM watch_activity")
    suspend fun clearActivity()

    @Query("DELETE FROM search_history")
    suspend fun clearSearches()

    @Query("DELETE FROM recent_search_items")
    suspend fun clearRecentItems()

    @Query("DELETE FROM title_update")
    suspend fun clearTitleUpdates()

    @Query("DELETE FROM release_reminder")
    suspend fun clearReminders()

    @Transaction
    suspend fun clear() {
        clearWatchlist()
        clearCategoryAssignments()
        clearCategories()
        clearProgress()
        clearActivity()
        clearSearches()
        clearRecentItems()
        clearTitleUpdates()
        clearReminders()
    }
}
