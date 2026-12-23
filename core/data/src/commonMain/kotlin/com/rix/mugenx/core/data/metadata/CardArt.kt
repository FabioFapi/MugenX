package com.rix.mugenx.core.data.metadata

import com.rix.mugenx.core.model.MediaItem

/**
 * What a card shows of a title from TMDB: its localized title, year and pictures. The poster is
 * only a fallback (see [withCardArt]).
 */
data class CardArt(val title: String?, val posterUrl: String?, val backdropUrl: String?, val year: Int?)

fun MediaItem.withCardArt(art: CardArt): MediaItem = copy(
    title = art.title ?: title,
    posterUrl = posterUrl.takeUnless { it.isNullOrBlank() } ?: art.posterUrl,
    backdropUrl = art.backdropUrl ?: backdropUrl,
    year = art.year ?: year,
)
