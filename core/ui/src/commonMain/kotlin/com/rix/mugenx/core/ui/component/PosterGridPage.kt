package com.rix.mugenx.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.resources.Res
import com.rix.mugenx.core.resources.common_back
import com.rix.mugenx.core.resources.common_retry
import com.rix.mugenx.core.ui.device.LocalIsTv
import com.rix.mugenx.core.ui.modifier.LocalShimmerState
import com.rix.mugenx.core.ui.modifier.ShimmerProvider
import com.rix.mugenx.core.ui.modifier.initialTvFocus
import org.jetbrains.compose.resources.stringResource

/**
 * "See all" page shared by the Home sections and the Search results of one source: a top bar with
 * back button (not on TV), title, optional subtitle and [actions], above [content] (usually a [PagedPosterGrid]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosterGridPage(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            navigationIcon = {
                if (!LocalIsTv.current) {
                    IconButton(onClick = onBack) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.common_back))
                    }
                }
            },
            actions = actions,
            windowInsets = WindowInsets(0),
        )
        content()
    }
}

@Composable
fun PagedPosterGrid(
    items: List<MediaItem>,
    canLoadMore: Boolean,
    isLoadingMore: Boolean,
    loadMoreFailed: Boolean,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onItemClick: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    itemKey: (MediaItem) -> Any = { it.id },
    contentPadding: PaddingValues = PaddingValues(16.dp),
    header: (@Composable () -> Unit)? = null,
    focusFirstItem: Boolean = false,
    columns: GridCells = posterGridCells(),
) {
    val gridState = rememberLazyGridState()
    val nearEnd by remember {
        derivedStateOf {
            val info = gridState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible >= info.totalItemsCount - LoadMoreThreshold
        }
    }
    LaunchedEffect(nearEnd, items.size, canLoadMore) {
        if (nearEnd && canLoadMore) onLoadMore()
    }

    LazyVerticalGrid(
        state = gridState,
        columns = columns,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        if (header != null) {
            item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") { header() }
        }
        items(items, key = itemKey) { item ->
            val focus = if (focusFirstItem && item === items.first()) {
                Modifier.initialTvFocus(ready = !LocalShimmerState.current.enabled)
            } else {
                Modifier
            }
            MediaCard(item = item, onClick = { onItemClick(item) }, modifier = focus)
        }
        if (isLoadingMore) {
            items(LoadMorePlaceholders, key = { it.id }, contentType = { "placeholder" }) { item ->
                ShimmerProvider(enabled = true) {
                    MediaCard(item = item, onClick = {})
                }
            }
        } else if (loadMoreFailed) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    TextButton(onClick = onRetry) { Text(stringResource(Res.string.common_retry)) }
                }
            }
        }
    }
}

private const val LoadMoreThreshold = 6

fun placeholderPosters(count: Int, prefix: String): List<MediaItem> = (1..count).map {
    MediaItem(
        id = "placeholder-$prefix-$it",
        sourceProviderId = "placeholder",
        type = MediaType.ANIME,
        title = "Titolo in caricamento",
        posterUrl = null,
        backdropUrl = null,
        year = 2024,
        score = 8.0,
    )
}

private val LoadMorePlaceholders = placeholderPosters(3, "load-more")
