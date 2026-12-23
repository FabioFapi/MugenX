package com.rix.mugenx.core.ui.component

import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import com.rix.mugenx.core.ui.platform.windowSizeDp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min

/**
 * Window-size helpers shared by the screens so phones, tablets and TVs get sensible poster sizes:
 * three columns on a phone, more and slightly larger posters as the window widens. Every size is
 * multiplied by [LocalPosterScale], the "Poster size" setting.
 */

val WideLayoutMinWidth = 600.dp

val TvSafeHorizontal = 48.dp
val TvSafeVertical = 27.dp

val LocalPosterScale = staticCompositionLocalOf { 1f }

class PosterGridCells(private val scale: Float = 1f) : GridCells {
    override fun Density.calculateCrossAxisCellSizes(availableSize: Int, spacing: Int): List<Int> {
        val minSize = (if (availableSize.toDp() >= WideLayoutMinWidth) 140.dp else 100.dp) * scale
        return with(GridCells.Adaptive(minSize)) { calculateCrossAxisCellSizes(availableSize, spacing) }
    }

    override fun equals(other: Any?): Boolean = other is PosterGridCells && other.scale == scale

    override fun hashCode(): Int = scale.hashCode()
}

@Composable
fun posterGridCells(): GridCells {
    val scale = LocalPosterScale.current
    return remember(scale) { PosterGridCells(scale) }
}

@Composable
fun shelfCardWidth(): Dp = (if (windowSizeDp().width >= WideLayoutMinWidth) 150.dp else 120.dp) * LocalPosterScale.current

@Composable
fun heroHeight(max: Dp): Dp = min(max, windowSizeDp().height * 0.6f)
