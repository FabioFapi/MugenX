package com.rix.mugenx.core.database

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** DAO for the watch activity (time watched per day, hour and title). */
@Dao
interface WatchActivityDao {
    @Query("SELECT * FROM watch_activity")
    fun observeAll(): Flow<List<WatchActivityEntity>>

    @Query("SELECT * FROM watch_activity WHERE day = :day AND hour = :hour AND providerId = :providerId AND titleId = :titleId LIMIT 1")
    suspend fun get(day: Int, hour: Int, providerId: String, titleId: String): WatchActivityEntity?

    @Query("SELECT COUNT(*) FROM watch_activity")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(entity: WatchActivityEntity)

    @Upsert
    suspend fun upsertAll(entities: List<WatchActivityEntity>)

    @Query("DELETE FROM watch_activity WHERE day = :day AND hour = :hour AND providerId = :providerId AND titleId = :titleId")
    suspend fun delete(day: Int, hour: Int, providerId: String, titleId: String)
}
