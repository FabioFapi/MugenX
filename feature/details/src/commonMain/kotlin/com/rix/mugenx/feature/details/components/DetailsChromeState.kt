package com.rix.mugenx.feature.details.components

import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

internal const val DetailsTitleBlockKey = "title-block"

/**
 * Scroll-dependent decoration of the details screen, read from the list layout:
 * - the title block's rounded top corners, which shrink as the block nears the top edge;
 * - whether the title has slid under the top bar, which then fills in.
 *
 * Everything is derived from where the list placed the title block, so scrolling only causes
 * redraws (and a recomposition when [titleUnderBar] flips).
 */
@Stable
internal class DetailsChromeState(private val list: LazyListState) {
    var titleEndInBlock by mutableFloatStateOf(Float.NaN)

    var topBarHeight by mutableIntStateOf(0)

    private fun titleBlock(): LazyListItemInfo? =
        list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == DetailsTitleBlockKey }

    val titleUnderBar: Boolean by derivedStateOf {
        val block = titleBlock()
        when {
            block == null -> list.firstVisibleItemIndex > 0
            titleEndInBlock.isNaN() -> false
            else -> block.offset + titleEndInBlock <= topBarHeight
        }
    }

    fun blockCorner(full: Float): Float {
        val block = titleBlock() ?: return 0f
        return block.offset.toFloat().coerceIn(0f, full)
    }
}

@Composable
internal fun rememberDetailsChromeState(list: LazyListState): DetailsChromeState = remember(list) { DetailsChromeState(list) }
