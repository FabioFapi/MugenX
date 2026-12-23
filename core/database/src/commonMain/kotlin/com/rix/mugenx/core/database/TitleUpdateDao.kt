package com.rix.mugenx.core.database

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** DAO for the new-episode check of saved titles. */
@Dao
interface TitleUpdateDao {
    @Query("SELECT * FROM title_update WHERE newEpisodeCount > 0 ORDER BY foundAtEpochMillis DESC")
    fun observeWithNewEpisodes(): Flow<List<TitleUpdateEntity>>

    @Query("SELECT * FROM title_update WHERE providerId = :providerId AND itemId = :itemId LIMIT 1")
    suspend fun get(providerId: String, itemId: String): TitleUpdateEntity?

    @Upsert
    suspend fun upsert(entity: TitleUpdateEntity)

    @Query("UPDATE title_update SET newEpisodeCount = 0 WHERE providerId = :providerId AND itemId = :itemId")
    suspend fun markSeen(providerId: String, itemId: String)

    @Query("UPDATE title_update SET newEpisodeCount = 0")
    suspend fun markAllSeen()

    @Query("DELETE FROM title_update WHERE providerId = :providerId AND itemId = :itemId")
    suspend fun delete(providerId: String, itemId: String)
}
