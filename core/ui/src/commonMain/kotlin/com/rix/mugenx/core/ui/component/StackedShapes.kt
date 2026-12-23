package com.rix.mugenx.core.ui.component

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Dp

/**
 * Shape of one element in a vertical stack of touching cards (Material 3 Expressive grouped
 * lists): the stack as a whole has [outer] corners, the joints between elements [inner] ones.
 * Each edge is decided on its own: the top edge is outer only for the first element, the bottom
 * edge only for the last.
 */
fun stackedItemShape(position: Int, total: Int, outer: Dp, inner: Dp): RoundedCornerShape {
    val top = if (position <= 0) outer else inner
    val bottom = if (position >= total - 1) outer else inner
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}
