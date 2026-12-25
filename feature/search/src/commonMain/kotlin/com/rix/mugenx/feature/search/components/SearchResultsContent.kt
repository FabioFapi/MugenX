package com.rix.mugenx.feature.search.components

import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.lazy.grid.itemsIndexed
import com.rix.mugenx.core.ui.modifier.focusHighlight
import com.rix.mugenx.core.ui.component.SeeAllCard
import com.rix.mugenx.core.ui.component.TvSafeVertical
import com.rix.mugenx.core.ui.component.TvSafeHorizontal
import com.rix.mugenx.core.ui.device.LocalIsTv
import androidx.compose.ui.graphics.RectangleShape
import com.rix.mugenx.core.ui.component.withTitleArt
import androidx.compose.ui.focus.focusRestorer
import com.rix.mugenx.core.ui.component.posterGridCells
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import com.rix.mugenx.core.ui.modifier.mouseDragScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.ui.image.AppAsyncImage
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.network.ContentLayoutOption
import com.rix.mugenx.core.network.SearchResultsViewOption
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.ui.component.ErrorState
import com.rix.mugenx.core.ui.component.MediaCard
import com.rix.mugenx.core.ui.modifier.ShimmerProvider
import com.rix.mugenx.core.ui.modifier.ShimmerTextShape
import com.rix.mugenx.core.ui.modifier.shimmer
import com.rix.mugenx.core.ui.text.asString
import com.rix.mugenx.feature.search.ProviderResults
import com.rix.mugenx.feature.search.ProviderStatus
import com.rix.mugenx.feature.search.SearchUiState
import com.rix.mugenx.feature.search.key
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

/**
 * Search results: errors and empty states, otherwise sections per provider or a single grid
 * or list, with paging and skeleton placeholders.
 */

private const val LoadMoreThreshold = 4

private fun placeholderItems(count: Int, prefix: String) = (1..count).map {
    MediaItem(
        id = "placeholder-$prefix-$it",
        sourceProviderId = "placeholder",
        type = MediaType.MOVIE,
        title = "Titolo in caricamento",
        posterUrl = null,
        backdropUrl = null,
        year = 2000,
    )
}

private val PlaceholderTop = placeholderItems(1, "top").single()
private val PlaceholderRow = placeholderItems(6, "row")
private val PlaceholderGrid = placeholderItems(12, "grid")
private val PlaceholderMore = placeholderItems(3, "more")

@Composable
internal fun SearchResultsContent(
    state: SearchUiState,
    posterWidth: Dp,
    actions: SearchActions,
    modifier: Modifier = Modifier,
    focusFirst: Boolean = false,
    onFirstFocused: () -> Unit = {},
    returnToSeeAll: String? = null,
    onReturnedToSeeAll: () -> Unit = {},
) {
    val first = Modifier.focusOnce(focusFirst, onFirstFocused)
    when {
        state.showNoProviders -> EmptyMessage(stringResource(Res.string.search_no_providers), modifier)
        state.everyProviderFailed -> ErrorState(
            message = stringResource(Res.string.search_failed),
            onRetry = actions.onRetry,
            modifier = modifier,
        )
        state.showEmpty -> EmptyMessage(
            text = if (state.filters.type != null) {
                stringResource(Res.string.search_no_results_filtered)
            } else {
                stringResource(Res.string.search_no_results, state.query)
            },
            modifier = modifier,
        )
        state.filters.view == SearchResultsViewOption.BY_PROVIDER ->
            {
            val seeAllFocus = Modifier.focusOnce(returnToSeeAll != null, onReturnedToSeeAll)
            ProviderSectionsList(state, posterWidth, actions, first, returnToSeeAll, seeAllFocus, modifier)
        }
        state.showSkeleton -> GridSkeleton(posterWidth, modifier)
        state.settings.contentLayout == ContentLayoutOption.LIST -> ResultsList(state, posterWidth, actions, first, modifier)
        else -> ResultsGrid(state, posterWidth, actions, first, modifier)
    }
}

@Composable
private fun ProviderSectionsList(
    state: SearchUiState,
    posterWidth: Dp,
    actions: SearchActions,
    first: Modifier,
    returnToSeeAll: String?,
    seeAllFocus: Modifier,
    modifier: Modifier = Modifier,
) {
    val endMargin = if (LocalIsTv.current) TvSafeHorizontal else 0.dp
    val cardPadding = Modifier.padding(
        start = SearchHorizontalPadding,
        end = SearchHorizontalPadding + endMargin,
        top = 8.dp,
        bottom = 8.dp,
    )
    val firstRow = state.visibleProviders.firstOrNull { it.status == ProviderStatus.Loaded && it.items.isNotEmpty() }
    val listState = rememberLazyListState()
    KeepPeopleInView(state, { !listState.canScrollBackward }) { listState.requestScrollToItem(0) }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomPadding()),
    ) {
        val top = state.topResult
        if (state.peopleFirst) {
            item(key = "people", contentType = "people") {
                PeopleSection(state, actions, first = if (firstRow == null) first else Modifier)
            }
        }
        when {
            top != null -> item(key = "top", contentType = "top") {
                BestMatchCard(
                    item = top,
                    providerName = state.topResultProviderName,
                    onOpen = { actions.onOpenItem(top) },
                    modifier = cardPadding.then(first),
                )
            }
            state.showSkeleton -> item(key = "top-skeleton", contentType = "top") {
                ShimmerProvider(enabled = true) {
                    BestMatchCard(
                        item = PlaceholderTop,
                        providerName = PlaceholderTop.title,
                        onOpen = {},
                        modifier = cardPadding,
                    )
                }
            }
        }
        state.visibleProviders.forEach { provider ->
            when (val status = provider.status) {
                ProviderStatus.Loading -> item(key = "provider-${provider.providerId}", contentType = "loading") {
                    ShimmerProvider(enabled = true) {
                        Column {
                            SearchSectionHeader(title = provider.providerName)
                            CardRow(PlaceholderRow, posterWidth, onClick = {})
                        }
                    }
                }
                is ProviderStatus.Failed -> item(key = "provider-${provider.providerId}", contentType = "failed") {
                    Column(modifier = Modifier.padding(end = endMargin)) {
                        SearchSectionHeader(title = provider.providerName)
                        InlineError(
                            message = status.message.asString(),
                            onRetry = { actions.onRetryProvider(provider.providerId) },
                        )
                    }
                }
                ProviderStatus.Loaded -> if (provider.items.isNotEmpty()) {
                    item(key = "provider-${provider.providerId}", contentType = "loaded") {
                        val takesFocus = top == null && provider.providerId == firstRow?.providerId
                        ProviderSection(
                            provider = provider,
                            posterWidth = posterWidth,
                            actions = actions,
                            first = if (takesFocus) first else Modifier,
                            seeAllFocus = if (provider.providerId == returnToSeeAll) seeAllFocus else Modifier,
                        )
                    }
                }
            }
        }
        if (state.people.isNotEmpty() && !state.peopleFirst) {
            item(key = "people", contentType = "people") { PeopleSection(state, actions) }
        }
    }
}

@Composable
private fun ProviderSection(
    provider: ProviderResults,
    posterWidth: Dp,
    actions: SearchActions,
    first: Modifier,
    seeAllFocus: Modifier,
) {
    val isTv = LocalIsTv.current
    Column {
        SearchSectionHeader(
            title = provider.providerName,
            subtitle = resultsCount(provider.items.size),
            actionLabel = if (isTv) null else stringResource(Res.string.home_see_all),
            onAction = { actions.onOpenSeeAll(provider.providerId) },
        )
        val rowState = rememberLazyListState()
        LoadMoreOnEnd(
            listState = rowState,
            enabled = provider.canLoadMore && !isTv,
            itemCount = provider.items.size,
            onLoadMore = { actions.onLoadMore(provider.providerId) },
        )
        CardRow(
            items = provider.items,
            posterWidth = posterWidth,
            onClick = actions.onOpenItem,
            state = rowState,
            first = first,
        ) {
            when {
                provider.fetchingNextPage -> item(key = "more-loading") { RowFooter(posterWidth) { CircularProgressIndicator() } }
                provider.nextPageError -> item(key = "more-failed") {
                    RowFooter(posterWidth) {
                        IconButton(onClick = { actions.onRetryLoadMore(provider.providerId) }) {
                            Icon(Icons.Filled.Refresh, contentDescription = stringResource(Res.string.common_retry))
                        }
                    }
                }
            }
            if (isTv) {
                item(key = "see-all") {
                    SeeAllCard(onClick = { actions.onOpenSeeAll(provider.providerId) }, width = posterWidth, modifier = seeAllFocus)
                }
            }
        }
    }
}

@Composable
private fun CardRow(
    items: List<MediaItem>,
    posterWidth: Dp,
    onClick: (MediaItem) -> Unit,
    state: LazyListState = rememberLazyListState(),
    first: Modifier = Modifier,
    footer: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {},
) {
    LazyRow(
        modifier = Modifier.focusRestorer().mouseDragScroll(state),
        state = state,
        contentPadding = PaddingValues(
            start = SearchHorizontalPadding,
            end = SearchHorizontalPadding + if (LocalIsTv.current) TvSafeHorizontal else 0.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(items, key = { _, item -> item.key }) { index, item ->
            Box(modifier = if (index == 0) first else Modifier) {
                MediaCard(item, onClick = { onClick(item) }, width = posterWidth)
            }
        }
        footer()
    }
}

@Composable
private fun RowFooter(posterWidth: Dp, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.width(posterWidth).aspectRatio(2f / 3f),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun ResultsGrid(
    state: SearchUiState,
    posterWidth: Dp,
    actions: SearchActions,
    first: Modifier,
    modifier: Modifier = Modifier,
) {
    val gridState = rememberLazyGridState()
    KeepPeopleInView(state, { !gridState.canScrollBackward }) { gridState.requestScrollToItem(0) }
    LoadMoreOnEnd(
        gridState = gridState,
        enabled = state.canLoadMore && !state.fetching,
        itemCount = state.gridItems.size,
        onLoadMore = actions.onLoadMoreAll,
    )
    LazyVerticalGrid(
        columns = posterGridCells(),
        state = gridState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = SearchHorizontalPadding, end = SearchHorizontalPadding, bottom = bottomPadding()),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.peopleFirst) {
            item(key = "people", span = { GridItemSpan(maxLineSpan) }, contentType = "people") {
                PeopleSection(state, actions, Modifier.beyondPadding(), if (state.hasAnyItem) Modifier else first)
            }
        }
        state.topResult?.let { top ->
            item(key = "top", span = { GridItemSpan(maxLineSpan) }, contentType = "top") {
                BestMatchCard(top, state.topResultProviderName, onOpen = { actions.onOpenItem(top) }, modifier = first)
            }
        }
        itemsIndexed(state.gridItemsWithoutTop, key = { _, item -> item.key }, contentType = { _, _ -> "card" }) { index, item ->
            Box(modifier = if (index == 0 && state.topResult == null) first else Modifier) {
                MediaCard(item, onClick = { actions.onOpenItem(item) })
            }
        }
        if (state.fetching) {
            items(PlaceholderMore, key = { it.key }, contentType = { "card" }) { item ->
                ShimmerProvider(enabled = true) { MediaCard(item, onClick = {}) }
            }
        }
        if (state.people.isNotEmpty() && !state.peopleFirst) {
            item(key = "people", span = { GridItemSpan(maxLineSpan) }, contentType = "people") {
                PeopleSection(state, actions, Modifier.beyondPadding())
            }
        }
        item(key = "footer", span = { GridItemSpan(maxLineSpan) }, contentType = "footer") {
            LoadMoreFooter(state.fetchingNextPage, state.nextPageError, onRetry = { actions.onRetryLoadMore(null) })
        }
    }
}

@Composable
private fun ResultsList(
    state: SearchUiState,
    posterWidth: Dp,
    actions: SearchActions,
    first: Modifier,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    KeepPeopleInView(state, { !listState.canScrollBackward }) { listState.requestScrollToItem(0) }
    LoadMoreOnEnd(
        listState = listState,
        enabled = state.canLoadMore && !state.fetching,
        itemCount = state.gridItems.size,
        onLoadMore = actions.onLoadMoreAll,
    )
    val items = state.gridItemsWithoutTop
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomPadding()),
        verticalArrangement = Arrangement.spacedBy(SegmentGap),
    ) {
        if (state.peopleFirst) {
            item(key = "people", contentType = "people") {
                PeopleSection(state, actions, first = if (state.hasAnyItem) Modifier else first)
            }
        }
        state.topResult?.let { top ->
            item(key = "top", contentType = "top") {
                BestMatchCard(
                    item = top,
                    providerName = state.topResultProviderName,
                    onOpen = { actions.onOpenItem(top) },
                    modifier = Modifier
                        .padding(start = SearchHorizontalPadding, end = SearchHorizontalPadding, bottom = 12.dp)
                        .then(first),
                )
            }
        }
        itemsIndexed(items, key = { _, item -> item.key }, contentType = { _, _ -> "row" }) { index, item ->
            Box(modifier = if (index == 0 && state.topResult == null) first else Modifier) {
                MediaListItem(item = item, index = index, count = items.size, onClick = { actions.onOpenItem(item) })
            }
        }
        if (state.people.isNotEmpty() && !state.peopleFirst) {
            item(key = "people", contentType = "people") { PeopleSection(state, actions) }
        }
        item(key = "footer", contentType = "footer") {
            LoadMoreFooter(state.fetchingNextPage || state.fetching, state.nextPageError, onRetry = { actions.onRetryLoadMore(null) })
        }
    }
}

@Composable
private fun KeepPeopleInView(state: SearchUiState, atTop: () -> Boolean, toTop: () -> Unit) {
    val shown = remember { booleanArrayOf(state.peopleFirst) }
    SideEffect {
        if (state.peopleFirst && !shown[0] && atTop()) toTop()
        shown[0] = state.peopleFirst
    }
}

private fun Modifier.beyondPadding(): Modifier = layout { measurable, constraints ->
    val side = SearchHorizontalPadding.roundToPx()
    val width = constraints.maxWidth + side * 2
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-side, 0) }
}

@Composable
private fun GridSkeleton(posterWidth: Dp, modifier: Modifier = Modifier) {
    ShimmerProvider(enabled = true, modifier = modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = posterGridCells(),
            contentPadding = PaddingValues(horizontal = SearchHorizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            userScrollEnabled = false,
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) { BestMatchCard(PlaceholderTop, PlaceholderTop.title, onOpen = {}) }
            items(PlaceholderGrid, key = { it.key }) { MediaCard(it, onClick = {}) }
        }
    }
}

@Composable
internal fun BestMatchCard(
    item: MediaItem,
    providerName: String?,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val art = item.withTitleArt()
    val shape = RoundedCornerShape(28.dp)
    val isTv = LocalIsTv.current
    Surface(
        onClick = onOpen,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .widthIn(max = 720.dp)
            .fillMaxWidth()
            .then(if (isTv) Modifier.focusHighlight(shape, focusedScale = 1f) else Modifier)
            .shimmer(shape),
    ) {
        Row(modifier = Modifier.padding(if (isTv) 12.dp else 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(
                modifier = Modifier
                    .width(if (isTv) 64.dp else 96.dp)
                    .aspectRatio(2f / 3f)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                if (art.posterUrl != null) {
                    AppAsyncImage(
                        model = art.posterUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        loadingShimmer = RectangleShape,
                    )
                } else {
                    Text(
                        text = art.title.take(1).uppercase(),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(Res.string.search_top_result),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = art.title,
                    style = if (isTv) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                    maxLines = if (isTv) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp).shimmer(ShimmerTextShape),
                )
                Text(
                    text = art.metaLine(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                providerName?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!isTv) {
                    Spacer(Modifier.height(12.dp))
                    FilledTonalButton(onClick = onOpen) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(Res.string.search_open))
                    }
                }
            }
        }
    }
}

@Composable
private fun bottomPadding(): Dp = if (LocalIsTv.current) TvSafeVertical else 24.dp

@Composable
private fun Modifier.focusOnce(pending: Boolean, onDone: () -> Unit): Modifier {
    if (!pending) return this
    val requester = remember { FocusRequester() }
    var attached by remember { mutableStateOf(false) }
    LaunchedEffect(attached) {
        if (!attached) return@LaunchedEffect
        withFrameNanos { }
        runCatching { requester.requestFocus() }
        onDone()
    }
    return focusRequester(requester).onGloballyPositioned { attached = true }
}

@Composable
internal fun LoadMoreFooter(isLoading: Boolean, failed: Boolean, onRetry: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        when {
            isLoading -> CircularProgressIndicator()
            failed -> InlineError(stringResource(Res.string.search_load_more_failed), onRetry)
        }
    }
}

@Composable
private fun InlineError(message: String, onRetry: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = SearchHorizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRetry) { Text(stringResource(Res.string.common_retry)) }
    }
}

@Composable
private fun EmptyMessage(text: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Filled.SearchOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(48.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

@Composable
internal fun LoadMoreOnEnd(
    listState: LazyListState,
    enabled: Boolean,
    itemCount: Int,
    onLoadMore: () -> Unit,
) {
    val currentOnLoadMore by rememberUpdatedState(onLoadMore)
    LaunchedEffect(listState, enabled, itemCount) {
        if (!enabled) return@LaunchedEffect
        snapshotFlow {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && (!listState.canScrollForward || lastVisible >= info.totalItemsCount - LoadMoreThreshold)
        }.distinctUntilChanged().filter { it }.collect { currentOnLoadMore() }
    }
}

@Composable
private fun LoadMoreOnEnd(
    gridState: LazyGridState,
    enabled: Boolean,
    itemCount: Int,
    onLoadMore: () -> Unit,
) {
    val currentOnLoadMore by rememberUpdatedState(onLoadMore)
    LaunchedEffect(gridState, enabled, itemCount) {
        if (!enabled) return@LaunchedEffect
        snapshotFlow {
            val info = gridState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && (!gridState.canScrollForward || lastVisible >= info.totalItemsCount - LoadMoreThreshold)
        }.distinctUntilChanged().filter { it }.collect { currentOnLoadMore() }
    }
}
