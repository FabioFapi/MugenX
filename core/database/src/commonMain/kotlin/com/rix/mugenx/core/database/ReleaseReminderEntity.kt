package com.rix.mugenx.core.database

import androidx.room.Entity

/**
 * Room entity of a release reminder set from the calendar: when the episode airs, a system
 * notification tells the user it is out. [episodeNumber] is -1 for a release without a number.
 */
@Entity(tableName = "release_reminder", primaryKeys = ["providerId", "itemId", "episodeNumber"])
data class ReleaseReminderEntity(
    val providerId: String,
    val itemId: String,
    val episodeNumber: Int,
    val title: String,
    val posterUrl: String?,
    val airingAtEpochMillis: Long,
    val createdAtEpochMillis: Long,
)
