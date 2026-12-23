package com.rix.mugenx.core.database

import androidx.room.Entity

/**
 * Result of the periodic new-episode check of a saved title: how many episodes it had at the last
 * check and how many appeared since the user last looked at the title.
 */
@Entity(tableName = "title_update", primaryKeys = ["providerId", "itemId"])
data class TitleUpdateEntity(
    val providerId: String,
    val itemId: String,
    val knownEpisodeCount: Int,
    val newEpisodeCount: Int,
    val lastNewEpisodeLabel: String?,
    val checkedAtEpochMillis: Long,
    val foundAtEpochMillis: Long,
)
