package com.rix.mugenx.core.database

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * DAO for the installed provider plugins.
 */

@Dao
interface InstalledPluginDao {
    @Query("SELECT * FROM installed_plugin")
    fun observeAll(): Flow<List<InstalledPluginEntity>>

    @Query("SELECT * FROM installed_plugin WHERE providerId = :providerId LIMIT 1")
    suspend fun get(providerId: String): InstalledPluginEntity?

    @Upsert
    suspend fun upsert(entity: InstalledPluginEntity)

    @Query("UPDATE installed_plugin SET nsfw = 1 WHERE providerId IN (:providerIds)")
    suspend fun markAdult(providerIds: List<String>)

    @Query("DELETE FROM installed_plugin WHERE providerId = :providerId")
    suspend fun delete(providerId: String)
}
