package com.rix.mugenx.feature.search.catalog

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

/** How the boxes of the catalog page are laid out. */
internal data class CatalogGridLayout(
    val columns: Int?,
    val tileHeight: Dp,
)

internal fun catalogGridLayout(metrics: CatalogMetrics, width: Dp, height: Dp, count: Int): CatalogGridLayout {
    val classic = CatalogGridLayout(columns = null, tileHeight = metrics.tileHeight)
    if (!metrics.wide || count == 0 || !width.value.isFinite() || !height.value.isFinite()) return classic

    val spacing = metrics.spacing
    val maxColumns = max(1, ((width + spacing) / (metrics.tileMinWidth + spacing)).toInt())
    var best = classic
    var leastBlank = Float.MAX_VALUE
    for (columns in maxColumns downTo min(MinFilledColumns, maxColumns)) {
        val rows = (count + columns - 1) / columns
        val tileHeight = ((height - spacing * (rows - 1)) / rows).coerceIn(metrics.tileHeight, metrics.tileMaxHeight)
        val tileWidth = (width - spacing * (columns - 1)) / columns
        if (tileWidth / tileHeight > MaxTileAspect) continue

        val blankBelow = (height - (tileHeight * rows + spacing * (rows - 1))).coerceAtLeast(0.dp)
        val blankPlaces = tileHeight * ((rows * columns - count).toFloat() / columns)
        val blank = (blankBelow + blankPlaces).value
        if (blank < leastBlank) {
            leastBlank = blank
            best = CatalogGridLayout(columns, tileHeight)
        }
    }
    return best
}

private const val MinFilledColumns = 2

private const val MaxTileAspect = 3.5f
