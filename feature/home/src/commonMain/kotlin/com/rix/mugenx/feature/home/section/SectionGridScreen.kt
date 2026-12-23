package com.rix.mugenx.feature.home.section

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.ui.component.ErrorState
import com.rix.mugenx.core.ui.component.PagedPosterGrid
import com.rix.mugenx.core.ui.component.PosterGridPage
import com.rix.mugenx.core.ui.state.SkeletonLayout
import com.rix.mugenx.feature.home.components.placeholderItems
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * "See all" screen of a Home section: paged grid of posters that loads more pages near the
 * end, with skeleton placeholders for the first page and for the following ones. The layout is
 * [PosterGridPage], the same as the Search "See all" of one source.
 */

private const val PlaceholderCount = 15

@Composable
fun SectionGridScreen(
    providerId: String,
    sectionId: String,
    title: String,
    onNavigateToDetails: (MediaItem) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SectionGridViewModel = koinViewModel { parametersOf(SectionRef(providerId, sectionId)) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    PosterGridPage(title = title, onBack = onBack, modifier = modifier) {
        SkeletonLayout(
            state = state,
            placeholder = { SectionGridData(items = placeholderItems(PlaceholderCount, "grid"), hasMore = false) },
            error = { message -> ErrorState(message = message, onRetry = viewModel::loadMore) },
            modifier = Modifier.fillMaxSize(),
        ) { data ->
            PagedPosterGrid(
                items = data.items,
                canLoadMore = data.hasMore && data.loadMoreError == null,
                isLoadingMore = data.isLoadingMore,
                loadMoreFailed = data.loadMoreError != null,
                onLoadMore = viewModel::loadMore,
                onRetry = viewModel::loadMore,
                onItemClick = onNavigateToDetails,
                focusFirstItem = true,
            )
        }
    }
}
