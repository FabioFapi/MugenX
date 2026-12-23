package com.rix.mugenx.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Room entity keeping an answer of TMDB, so the same request is not made again for a while and
 * the last good answer can stand in when TMDB cannot be reached. [requestKey] is the request
 * with its parameters (language included, never the API key); [body] null means TMDB answered
 * that there is no such title. [size] is the length of the body, to limit the space used.
 */
@Entity(tableName = "tmdb_response")
data class TmdbResponseEntity(
    @PrimaryKey val requestKey: String,
    val body: String?,
    val size: Int,
    val savedAtEpochMillis: Long,
)
