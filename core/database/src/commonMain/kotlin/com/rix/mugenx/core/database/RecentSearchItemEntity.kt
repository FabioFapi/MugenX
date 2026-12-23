package com.rix.mugenx.core.database

import androidx.room.Entity

/**
 * Room entity of a title opened from search. The MediaItem is stored as JSON: the database
 * module does not depend on core:model, the repository handles (de)serialization.
 */

@Entity(tableName = "recent_search_items", primaryKeys = ["providerId", "itemId"])
data class RecentSearchItemEntity(
    val providerId: String,
    val itemId: String,
    val itemJson: String,
    val openedAtEpochMillis: Long,
)
