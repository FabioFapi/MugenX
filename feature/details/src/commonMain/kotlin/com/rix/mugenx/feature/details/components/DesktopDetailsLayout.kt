package com.rix.mugenx.feature.details.components

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.data.tmdb.TmdbImages
import com.rix.mugenx.core.ui.platform.AppVerticalScrollbar
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Desktop details (expanded windows with a mouse): one wide banner across the window, the
 * title block written over its lower left, and the content below it in a column that scrolls
 * with the banner. Seasons and episodes live in a card that floats at the right, over the
 * banner: it starts high on the page and, as the page scrolls, climbs until it sits just under
 * the top bar, where it stays. Its head (version, episode count, download) stays put and only the
 * episode rows scroll under it. One scroll gesture over the card does both, in order: it first
 * lifts the card (the page scrolls) and, once the card sits under the top bar, scrolls the rows;
 * going back, the rows come back to their start first, then the card comes down. With few
 * episodes, all visible where the card starts, the card does not climb at all.
 *
 * This is only the frame. The screen supplies the blocks: [titleBlock] (given the height of the
 * list item it must fill), the [content] items of the main column, the card's fixed
 * [episodesHeader] and the [episodes] rows, shown only when [showEpisodes]. The title block must be the item that carries
 * [DetailsTitleBlockKey] (this frame adds it), so the top bar knows when the title is hidden.
 */

private val ContentPeek = 220.dp

private val BannerMinHeight = 380.dp
private val BannerMaxHeight = 800.dp

private const val BackdropAspect = 16f / 9f

private val TitleOverhang = 56.dp

private const val CardTopShare = 0.46f
private val CardShape = RoundedCornerShape(28.dp)
private val CardMinWidth = 400.dp
private val CardMaxWidth = 460.dp
private const val CardWidthShare = 0.32f
private const val CardMaxShare = 0.46f
private val CardEndMargin = 16.dp
private val CardBottomMargin = 16.dp
private val CardGap = 24.dp

private val CardPinnedGap = 8.dp

internal fun desktopBannerHeight(windowWidth: Dp, windowHeight: Dp): Dp {
    val fitting = windowHeight - ContentPeek - TitleOverhang
    val natural = windowWidth / BackdropAspect
    return minOf(fitting, natural).coerceIn(BannerMinHeight, BannerMaxHeight)
}

private class CardScrollLink(
    private val page: LazyListState,
    private val rows: LazyListState,
    private val pageScrolled: () -> Float,
    private val fullClimb: () -> Float,
) {
    var applied = 0f

    private val overflows by derivedStateOf {
        val info = rows.layoutInfo
        val visible = info.visibleItemsInfo
        when {
            info.totalItemsCount == 0 -> false
            visible.size < info.totalItemsCount -> true
            else -> {
                val content = visible.sumOf { it.size } + info.beforeContentPadding + info.afterContentPadding
                content > info.viewportSize.height - applied
            }
        }
    }

    private fun total(): Float = if (overflows) fullClimb().coerceAtLeast(0f) else 0f

    private var extra by mutableFloatStateOf(0f)

    fun climbed(): Float = max(pageScrolled(), extra).coerceIn(0f, total())

    fun lift(px: Float): Float {
        val room = total() - climbed()
        if (px <= 0f || room <= 0.5f) return 0f
        val wanted = min(px, room)
        val byPage = page.dispatchRawDelta(wanted)
        val rest = wanted - byPage
        if (rest > 0.5f) extra = min(extra + rest, total())
        return wanted
    }

    fun lower(px: Float): Float {
        if (px <= 0f) return 0f
        var used = if (page.canScrollBackward) -page.dispatchRawDelta(-px) else 0f
        if (extra > 0f && used < px) {
            val back = min(extra, px - used)
            extra -= back
            used += back
        }
        return used
    }

    val nested = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
            if (available.y < 0f) Offset(0f, -lift(-available.y)) else Offset.Zero

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
            if (available.y > 0f) Offset(0f, lower(available.y)) else Offset.Zero
    }

    val head = ScrollableState { delta -> if (delta < 0f) -lift(-delta) else lower(delta) }
}

@Composable
internal fun DesktopDetailsLayout(
    imageUrl: String?,
    listState: LazyListState,
    topBarHeightPx: () -> Int,
    showEpisodes: Boolean,
    titleBlock: @Composable (height: Dp) -> Unit,
    content: LazyListScope.() -> Unit,
    episodesHeader: @Composable () -> Unit,
    episodes: LazyListScope.() -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val bannerHeight = desktopBannerHeight(maxWidth, maxHeight)
        val cardWidth = (maxWidth * CardWidthShare).coerceIn(CardMinWidth, CardMaxWidth).coerceAtMost(maxWidth * CardMaxShare)
        val reserved = if (showEpisodes) cardWidth + CardEndMargin + CardGap else 0.dp
        val bannerPx = with(density) { bannerHeight.toPx() }
        val scrolled: () -> Float = {
            if (listState.firstVisibleItemIndex > 0) bannerPx else listState.firstVisibleItemScrollOffset.toFloat()
        }

        val sharpUrl = imageUrl?.let { TmdbImages.backdropFor(it, with(density) { maxWidth.roundToPx() }) }
        DetailsHeroImage(
            imageUrl = sharpUrl,
            height = bannerHeight,
            wide = true,
            overlaidTitle = true,
            modifier = Modifier.graphicsLayer { translationY = -scrolled() },
        )

        Box(modifier = Modifier.fillMaxSize().padding(end = reserved)) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                item(key = DetailsTitleBlockKey, contentType = "header") {
                    titleBlock(bannerHeight + TitleOverhang)
                }
                content()
            }
            AppVerticalScrollbar(listState, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        }

        if (showEpisodes) {
            val episodesState = rememberLazyListState()
            val baseTop = bannerPx * CardTopShare
            val bottomMargin = with(density) { CardBottomMargin.roundToPx() }
            val pinnedGap = with(density) { CardPinnedGap.roundToPx() }
            val pinnedTop: () -> Int = { topBarHeightPx() + pinnedGap }
            val link = remember(listState, episodesState) { CardScrollLink(listState, episodesState, scrolled) { baseTop - pinnedTop() } }
            Surface(
                shape = CardShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = CardEndMargin)
                    .width(cardWidth)
                    .layout { measurable, constraints ->
                        val top = max(pinnedTop(), (baseTop - link.climbed()).roundToInt())
                        link.applied = (baseTop - top).coerceAtLeast(0f)
                        val height = (constraints.maxHeight - top - bottomMargin).coerceAtLeast(0)
                        val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                        layout(placeable.width, constraints.maxHeight) { placeable.place(0, top) }
                    },
            ) {
                Column(modifier = Modifier.fillMaxSize().padding(top = 16.dp).nestedScroll(link.nested)) {
                    Box(modifier = Modifier.scrollable(link.head, Orientation.Vertical)) { episodesHeader() }
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (episodesState.canScrollBackward) 1f else 0f),
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        LazyColumn(
                            state = episodesState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
                        ) {
                            episodes()
                        }
                        AppVerticalScrollbar(episodesState, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
                    }
                }
            }
        }
    }
}
