package com.rix.mugenx.core.database

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * DAO for the calendar's release reminders.
 */
@Dao
interface ReleaseReminderDao {
    @Query("SELECT * FROM release_reminder ORDER BY airingAtEpochMillis")
    fun observeAll(): Flow<List<ReleaseReminderEntity>>

    @Query("SELECT * FROM release_reminder ORDER BY airingAtEpochMillis")
    suspend fun getAll(): List<ReleaseReminderEntity>

    @Query("SELECT * FROM release_reminder WHERE providerId = :providerId AND itemId = :itemId AND episodeNumber = :episodeNumber LIMIT 1")
    suspend fun get(providerId: String, itemId: String, episodeNumber: Int): ReleaseReminderEntity?

    @Upsert
    suspend fun upsert(entity: ReleaseReminderEntity)

    @Query("DELETE FROM release_reminder WHERE providerId = :providerId AND itemId = :itemId AND episodeNumber = :episodeNumber")
    suspend fun delete(providerId: String, itemId: String, episodeNumber: Int)
}
