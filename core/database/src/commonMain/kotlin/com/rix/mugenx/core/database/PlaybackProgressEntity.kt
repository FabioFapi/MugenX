package com.rix.mugenx.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import kotlinx.serialization.Serializable

/**
 * Room entity of the playback position of a title. For an episode it also records the series it
 * belongs to, the version being watched (such as SUB or ITA) and a label such as "Episode 3",
 * so "Continue watching" can show one card per series and version. A card removed from that
 * row is hidden until the title is played again.
 */

@Serializable
@Entity(tableName = "playback_progress", primaryKeys = ["providerId", "itemId"])
data class PlaybackProgressEntity(
    val providerId: String,
    val itemId: String,
    val title: String,
    val posterUrl: String?,
    val type: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAtEpochMillis: Long,
    val seriesId: String? = null,
    val seriesTitle: String? = null,
    val seriesPosterUrl: String? = null,
    val seriesBackdropUrl: String? = null,
    val seriesType: String? = null,
    val version: String? = null,
    val episodeLabel: String? = null,
    @ColumnInfo(defaultValue = "0")
    val hiddenFromContinueWatching: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val hiddenFromHistory: Boolean = false,
)
