package com.rix.mugenx.feature.home.components

import androidx.compose.runtime.Composable
import com.rix.mugenx.core.model.HomeSection
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.ui.device.LocalIsTv

/**
 * A section of the source in the shape that suits it, so a Home with many rows is not a list of
 * identical ones: short sections and charts are a ranked carousel (of a chart, its first ten),
 * the others are poster rows, one in three with larger posters. On TV a long chart stays a row,
 * whose last card opens all of it.
 */

internal enum class ShelfShape { CAROUSEL, POSTERS, LARGE_POSTERS }

internal fun shelfShapes(sections: List<HomeSection>, isTv: Boolean): List<ShelfShape> {
    var rows = 0
    return sections.map { section ->
        when {
            section.items.size <= MAX_CAROUSEL_ITEMS || (section.ranked && !isTv) -> ShelfShape.CAROUSEL
            ++rows % LARGE_EVERY == 0 -> ShelfShape.LARGE_POSTERS
            else -> ShelfShape.POSTERS
        }
    }
}

@Composable
internal fun HomeSectionShelf(
    section: HomeSection,
    shape: ShelfShape,
    onItemClick: (MediaItem) -> Unit,
    onSeeAll: () -> Unit,
) {
    if (shape == ShelfShape.CAROUSEL) {
        HomeCarouselShelf(
            title = section.title,
            mediaItems = section.items.take(MAX_CAROUSEL_ITEMS),
            onItemClick = onItemClick,
            onSeeAll = onSeeAll.takeIf { section.items.size > MAX_CAROUSEL_ITEMS && !LocalIsTv.current },
        )
    } else {
        HomeShelf(
            title = section.title,
            mediaItems = section.items,
            onItemClick = onItemClick,
            onSeeAll = onSeeAll,
            scale = if (shape == ShelfShape.LARGE_POSTERS) LARGE_SCALE else 1f,
        )
    }
}

private const val LARGE_EVERY = 3
private const val LARGE_SCALE = 1.35f
