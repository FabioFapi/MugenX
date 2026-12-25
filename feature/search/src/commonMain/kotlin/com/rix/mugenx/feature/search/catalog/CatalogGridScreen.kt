package com.rix.mugenx.feature.search.catalog

import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import com.rix.mugenx.core.ui.component.posterGridCells
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.ui.component.ErrorState
import com.rix.mugenx.core.ui.component.PagedPosterGrid
import com.rix.mugenx.core.ui.component.PosterGridPage
import com.rix.mugenx.core.ui.state.SkeletonLayout
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Titles of a catalog category: paged grid of posters, laid out as the Home and Search
 * "See all" pages.
 */

private const val PlaceholderCount = 15

@Composable
fun CatalogGridScreen(
    destination: CatalogDestination.Grid,
    onNavigateToDetails: (MediaItem) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CatalogGridViewModel = koinViewModel(
        key = "catalog-grid/${destination.providerId}/${destination.filters}",
    ) { parametersOf(CatalogGridRef(destination.providerId, destination.filters)) },
) {
    PosterGridPage(
        title = destination.title,
        subtitle = destination.subtitle,
        onBack = onBack,
        modifier = modifier,
        actions = { AddToHomeButton(destination.providerId, destination.path) },
    ) {
        CatalogTitlesGrid(viewModel = viewModel, onItemClick = onNavigateToDetails, modifier = Modifier.fillMaxSize())
    }
}

@Composable
internal fun CatalogTitlesGrid(
    providerId: String,
    filters: Map<String, Set<String>>,
    onItemClick: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    columns: GridCells = posterGridCells(),
    header: (@Composable () -> Unit)? = null,
) {
    val viewModel: CatalogGridViewModel = koinViewModel(key = "catalog-grid/$providerId/$filters") {
        parametersOf(CatalogGridRef(providerId, filters))
    }
    CatalogTitlesGrid(viewModel, onItemClick, modifier, contentPadding, columns, header)
}

@Composable
private fun CatalogTitlesGrid(
    viewModel: CatalogGridViewModel,
    onItemClick: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    columns: GridCells = posterGridCells(),
    header: (@Composable () -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    DisposableEffect(viewModel) {
        viewModel.onShown()
        onDispose { viewModel.onHidden() }
    }
    SkeletonLayout(
        state = state,
        placeholder = { CatalogGridData(items = placeholderItems, hasMore = false) },
        error = { message ->
            Column(modifier = Modifier.fillMaxSize().padding(contentPadding)) {
                header?.invoke()
                Box(modifier = Modifier.weight(1f)) { ErrorState(message = message, onRetry = viewModel::loadMore) }
            }
        },
        modifier = modifier,
    ) { data ->
        PagedPosterGrid(
            items = data.items,
            canLoadMore = data.hasMore && data.loadMoreError == null,
            isLoadingMore = data.isLoadingMore,
            loadMoreFailed = data.loadMoreError != null,
            onLoadMore = viewModel::loadMore,
            onRetry = viewModel::loadMore,
            onItemClick = onItemClick,
            contentPadding = contentPadding,
            header = header,
            columns = columns,
        )
    }
}

private val placeholderItems: List<MediaItem> = (1..PlaceholderCount).map { index ->
    MediaItem(
        id = "placeholder-catalog-$index",
        sourceProviderId = "placeholder",
        type = MediaType.ANIME,
        title = "Titolo in caricamento",
        posterUrl = null,
        backdropUrl = null,
        year = 2024,
    )
}
