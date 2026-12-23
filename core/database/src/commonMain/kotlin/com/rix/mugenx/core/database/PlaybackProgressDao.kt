package com.rix.mugenx.core.database

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * DAO for playback positions. "Continue watching" reads every position, most recent first, and
 * keeps the latest one per series and version.
 */

@Dao
interface PlaybackProgressDao {
    @Query("SELECT * FROM playback_progress WHERE durationMs > 0 ORDER BY updatedAtEpochMillis DESC")
    fun observeRecent(): Flow<List<PlaybackProgressEntity>>

    @Query("SELECT * FROM playback_progress")
    fun observeAll(): Flow<List<PlaybackProgressEntity>>

    @Query("SELECT * FROM playback_progress WHERE providerId = :providerId AND itemId = :itemId LIMIT 1")
    suspend fun get(providerId: String, itemId: String): PlaybackProgressEntity?

    @Upsert
    suspend fun upsert(entity: PlaybackProgressEntity)

    @Query("SELECT * FROM playback_progress WHERE providerId = :providerId")
    fun observeByProvider(providerId: String): Flow<List<PlaybackProgressEntity>>

    @Query("UPDATE playback_progress SET hiddenFromContinueWatching = 1 WHERE providerId = :providerId AND itemId = :itemId")
    suspend fun hideFromContinueWatching(providerId: String, itemId: String)

    @Query("SELECT * FROM playback_progress WHERE durationMs > 0 AND hiddenFromHistory = 0 ORDER BY updatedAtEpochMillis DESC")
    fun observeHistory(): Flow<List<PlaybackProgressEntity>>

    @Query("UPDATE playback_progress SET hiddenFromHistory = 1 WHERE providerId = :providerId AND itemId = :itemId")
    suspend fun hideFromHistory(providerId: String, itemId: String)

    @Query("UPDATE playback_progress SET hiddenFromHistory = 1")
    suspend fun hideAllFromHistory()

    @Query("UPDATE playback_progress SET hiddenFromHistory = 0 WHERE providerId = :providerId AND itemId = :itemId")
    suspend fun showInHistory(providerId: String, itemId: String)

    @Query("DELETE FROM playback_progress WHERE providerId = :providerId AND itemId = :itemId")
    suspend fun delete(providerId: String, itemId: String)
}
