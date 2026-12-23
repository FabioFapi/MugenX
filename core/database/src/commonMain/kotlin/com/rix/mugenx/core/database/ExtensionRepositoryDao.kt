package com.rix.mugenx.core.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * DAO for the extension repositories added by the user.
 */

@Dao
interface ExtensionRepositoryDao {
    @Query("SELECT * FROM extension_repository ORDER BY addedAtEpochMillis DESC")
    fun observeAll(): Flow<List<ExtensionRepositoryEntity>>

    @Upsert
    suspend fun upsert(entity: ExtensionRepositoryEntity)

    @Delete
    suspend fun delete(entity: ExtensionRepositoryEntity)
}
