package com.rix.mugenx.core.database

import androidx.room.Entity

/**
 * Room entity of a past search query.
 */

@Entity(tableName = "search_history", primaryKeys = ["query"])
data class SearchHistoryEntity(
    val query: String,
    val searchedAtEpochMillis: Long,
)
