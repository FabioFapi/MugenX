package com.rix.mugenx.core.database

import androidx.room.Entity
import kotlinx.serialization.Serializable

/**
 * Room entity of a title saved in the local library with its watch status.
 */

@Serializable
@Entity(tableName = "watchlist", primaryKeys = ["providerId", "itemId"])
data class WatchlistEntity(
    val providerId: String,
    val itemId: String,
    val title: String,
    val posterUrl: String?,
    val type: String,
    val status: String,
    val addedAtEpochMillis: Long,
)
