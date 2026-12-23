package com.rix.mugenx.core.database

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * DAO for the enabled/disabled state of each provider.
 */

@Dao
interface ProviderStateDao {
    @Query("SELECT * FROM provider_state")
    fun observeAll(): Flow<List<ProviderStateEntity>>

    @Upsert
    suspend fun upsert(state: ProviderStateEntity)
}
