package com.rix.mugenx.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * A user-defined library category (for example "Weekend", "With friends"), shown as a tab in the
 * library. Titles join categories through WatchlistCategoryEntity; a title can be in several.
 */
@Serializable
@Entity(tableName = "library_category")
data class LibraryCategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val position: Int,
)

@Serializable
@Entity(tableName = "watchlist_category", primaryKeys = ["providerId", "itemId", "categoryId"])
data class WatchlistCategoryEntity(
    val providerId: String,
    val itemId: String,
    val categoryId: Long,
)
