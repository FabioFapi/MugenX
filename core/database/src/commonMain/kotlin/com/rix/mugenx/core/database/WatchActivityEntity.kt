package com.rix.mugenx.core.database

import androidx.room.Entity
import kotlinx.serialization.Serializable

/**
 * Time actually watched, per local day and hour and per title (a series, or a movie): the
 * playback positions keep only the furthest point of each episode, this keeps when and how much
 * was watched, rewatches included. [day] is the local epoch day, [hour] 0..23. [titleId] is the
 * series id, or the item id for a movie or an episode without its series; [title] its name.
 */
@Serializable
@Entity(tableName = "watch_activity", primaryKeys = ["day", "hour", "providerId", "titleId"])
data class WatchActivityEntity(
    val day: Int,
    val hour: Int,
    val providerId: String,
    val titleId: String,
    val title: String,
    val watchedMs: Long,
    val updatedAtEpochMillis: Long,
)
