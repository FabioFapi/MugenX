package com.rix.mugenx.feature.home.components

import com.rix.mugenx.core.data.OwnRow
import com.rix.mugenx.core.model.HomeSection
import com.rix.mugenx.feature.home.HomeRow
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType

/**
 * Placeholder items, featured title and sections for the Home skeleton.
 */

private fun placeholderItem(id: String) = MediaItem(
    id = "placeholder-$id",
    sourceProviderId = "placeholder",
    type = MediaType.ANIME,
    title = "Titolo in caricamento",
    posterUrl = null,
    backdropUrl = null,
    year = 2024,
    score = 8.0,
)

internal fun placeholderItems(count: Int, prefix: String): List<MediaItem> =
    (1..count).map { placeholderItem("$prefix-$it") }

internal val placeholderFeatured: MediaItem = placeholderItem("featured")

internal val placeholderSections: List<HomeSection> = listOf(
    HomeSection(
        id = "placeholder-carousel",
        title = "Sezione in caricamento",
        items = (1..MAX_CAROUSEL_ITEMS).map { placeholderItem("carousel-$it") },
    ),
) + (1..2).map { section ->
    HomeSection(
        id = "placeholder-shelf-$section",
        title = "Sezione in caricamento",
        items = (1..MAX_CAROUSEL_ITEMS + 2).map { placeholderItem("shelf-$section-$it") },
    )
}

internal val placeholderRows: List<HomeRow> =
    listOf(HomeRow.Own(OwnRow.CONTINUE_WATCHING), HomeRow.Own(OwnRow.NEW_EPISODES)) + placeholderSections.map { HomeRow.Section(it) }
