package com.rix.mugenx.core.database

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

/**
 * DAO for the saved answers of TMDB.
 */
@Dao
interface TmdbResponseDao {
    @Query("SELECT * FROM tmdb_response WHERE requestKey = :requestKey LIMIT 1")
    suspend fun get(requestKey: String): TmdbResponseEntity?

    @Upsert
    suspend fun upsert(entity: TmdbResponseEntity)

    @Query("DELETE FROM tmdb_response WHERE savedAtEpochMillis < :epochMillis")
    suspend fun deleteSavedBefore(epochMillis: Long)

    @Query(
        "DELETE FROM tmdb_response WHERE requestKey IN (SELECT requestKey FROM " +
            "(SELECT requestKey, SUM(size) OVER (ORDER BY savedAtEpochMillis DESC, requestKey) AS total FROM tmdb_response) " +
            "WHERE total > :maxSize)",
    )
    suspend fun trimToSize(maxSize: Long)
}
