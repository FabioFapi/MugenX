package com.rix.mugenx.core.database

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * DAO for the titles opened from search. Inserting moves an item to the top and keeps
 * only the latest MAX_RECENT_SEARCH_ITEMS.
 */

const val MAX_RECENT_SEARCH_ITEMS = 12

@Dao
interface RecentSearchItemDao {
    @Query("SELECT * FROM recent_search_items ORDER BY openedAtEpochMillis DESC LIMIT $MAX_RECENT_SEARCH_ITEMS")
    fun observeRecent(): Flow<List<RecentSearchItemEntity>>

    @Upsert
    suspend fun upsert(entity: RecentSearchItemEntity)

    @Query(
        "DELETE FROM recent_search_items WHERE (providerId || '/' || itemId) NOT IN " +
            "(SELECT providerId || '/' || itemId FROM recent_search_items ORDER BY openedAtEpochMillis DESC LIMIT $MAX_RECENT_SEARCH_ITEMS)",
    )
    suspend fun trim()

    @Transaction
    suspend fun record(entity: RecentSearchItemEntity) {
        upsert(entity)
        trim()
    }

    @Query("DELETE FROM recent_search_items WHERE providerId = :providerId AND itemId = :itemId")
    suspend fun delete(providerId: String, itemId: String)

    @Query("DELETE FROM recent_search_items")
    suspend fun clear()
}
