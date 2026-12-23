package com.rix.mugenx.core.ui.modifier

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import com.rix.mugenx.core.ui.device.LocalIsTv

/*
 * How lists scroll to follow the remote's focus on TV.
 *
 * On Android TV Compose scrolls on every focus move so that the leading edge of the focused
 * element sits at 30% of the list, even when the element was already fully on screen. On a page
 * that opens with a banner this throws the banner away as soon as the first button takes the
 * focus, and a Home whose banner is focused scrolls under its own top edge. Vertical pages use
 * [ProvideTvPageScroll] instead: a focused element that is already in view does not move the
 * page. Horizontal rows keep the 30% pivot ([ProvideTvRowScroll]), which is what makes a row of
 * posters glide under a fixed focus.
 */

private const val PivotFraction = 0.3f

private const val PageMarginFraction = 0.04f

internal fun tvPivotScrollDistance(offset: Float, size: Float, containerSize: Float, topInset: Float = 0f): Float {
    val pivot = maxOf(PivotFraction * containerSize, topInset)
    val fitsBelowPivot = containerSize - pivot >= size || size > containerSize
    val target = if (fitsBelowPivot) pivot else containerSize - size
    return offset - target
}

internal fun tvPageScrollDistance(offset: Float, size: Float, containerSize: Float, topInset: Float = 0f): Float {
    val margin = containerSize * PageMarginFraction
    val inView = offset >= maxOf(margin, topInset) && offset + size <= containerSize - margin
    return if (inView) 0f else tvPivotScrollDistance(offset, size, containerSize, topInset)
}

private class TvPageBringIntoViewSpec(private val topInset: () -> Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        tvPageScrollDistance(offset, size, containerSize, topInset())
}

private object TvRowBringIntoViewSpec : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        tvPivotScrollDistance(offset, size, containerSize)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProvideTvPageScroll(topInset: () -> Int = { 0 }, content: @Composable () -> Unit) {
    if (!LocalIsTv.current) {
        content()
        return
    }
    val latestInset by rememberUpdatedState(topInset)
    val spec = remember { TvPageBringIntoViewSpec { latestInset().toFloat() } }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec, content = content)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProvideTvRowScroll(content: @Composable () -> Unit) {
    if (!LocalIsTv.current) {
        content()
        return
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides TvRowBringIntoViewSpec, content = content)
}

@Composable
fun Modifier.tvScrollToTopOnFocus(state: LazyListState): Modifier {
    if (!LocalIsTv.current) return this
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(focused) {
        if (focused && state.canScrollBackward) state.animateScrollToItem(0)
    }
    return onFocusChanged { focused = it.hasFocus }
}
