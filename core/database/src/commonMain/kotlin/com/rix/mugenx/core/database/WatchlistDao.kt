package com.rix.mugenx.core.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * DAO for the local library (watchlist).
 */

@Dao
interface WatchlistDao {
    @Query("SELECT * FROM watchlist ORDER BY addedAtEpochMillis DESC")
    fun observeAll(): Flow<List<WatchlistEntity>>

    @Query("SELECT * FROM watchlist WHERE providerId = :providerId AND itemId = :itemId LIMIT 1")
    fun observeOne(providerId: String, itemId: String): Flow<WatchlistEntity?>

    @Query("SELECT EXISTS(SELECT 1 FROM watchlist WHERE providerId = :providerId AND itemId = :itemId)")
    fun observeIsSaved(providerId: String, itemId: String): Flow<Boolean>

    @Upsert
    suspend fun upsert(entity: WatchlistEntity)

    @Delete
    suspend fun delete(entity: WatchlistEntity)
}
