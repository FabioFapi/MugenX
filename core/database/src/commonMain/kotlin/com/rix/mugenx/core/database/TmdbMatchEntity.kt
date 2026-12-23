package com.rix.mugenx.core.database

import androidx.room.Entity
import kotlinx.serialization.Serializable

/**
 * Room entity tying a provider's title to its TMDB page, so covers and titles in lists are
 * known without searching again. [tmdbId] null means "searched, not found" (retried after a
 * while, see [checkedAtEpochMillis]) or, with [manual], "the user chose the source's data".
 * [season] is the TMDB season of a title that sites split by season (anime), null for the whole
 * title. Title, poster, backdrop and year are a snapshot in [language] for the cards.
 */
@Serializable
@Entity(tableName = "tmdb_match", primaryKeys = ["providerId", "itemId"])
data class TmdbMatchEntity(
    val providerId: String,
    val itemId: String,
    val kind: String?,
    val tmdbId: Int?,
    val season: Int?,
    val manual: Boolean,
    val title: String?,
    val posterUrl: String?,
    val backdropUrl: String?,
    val year: Int?,
    val language: String,
    val checkedAtEpochMillis: Long,
)
