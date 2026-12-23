package com.rix.mugenx.core.database

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * DAO for the TMDB matches of the providers' titles.
 */
@Dao
interface TmdbMatchDao {
    @Query("SELECT * FROM tmdb_match WHERE providerId = :providerId AND itemId = :itemId LIMIT 1")
    suspend fun get(providerId: String, itemId: String): TmdbMatchEntity?

    @Query("SELECT * FROM tmdb_match WHERE providerId = :providerId AND itemId = :itemId LIMIT 1")
    fun observe(providerId: String, itemId: String): Flow<TmdbMatchEntity?>

    @Query("SELECT * FROM tmdb_match WHERE manual = 1")
    suspend fun manual(): List<TmdbMatchEntity>

    @Upsert
    suspend fun upsert(entity: TmdbMatchEntity)

    @Query("DELETE FROM tmdb_match WHERE providerId = :providerId AND itemId = :itemId")
    suspend fun delete(providerId: String, itemId: String)
}
