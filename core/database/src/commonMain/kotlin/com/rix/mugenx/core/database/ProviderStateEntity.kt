package com.rix.mugenx.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * Room entity of a provider's enabled state.
 */

@Serializable
@Entity(tableName = "provider_state")
data class ProviderStateEntity(
    @PrimaryKey val providerId: String,
    val enabled: Boolean,
)
