package com.rix.mugenx.feature.search.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.rix.mugenx.core.ui.component.PagedPosterGrid
import com.rix.mugenx.core.ui.component.PosterGridPage
import com.rix.mugenx.feature.search.ProviderResults
import com.rix.mugenx.feature.search.key

/**
 * "See all" for a single source: the same page as a Home section's "See all" ([PosterGridPage]),
 * a poster grid that loads more pages while scrolling. It replaces the search content, on every
 * device; Back returns to the results.
 */
@Composable
internal fun SeeAllScreen(provider: ProviderResults, actions: SearchActions, modifier: Modifier = Modifier) {
    PosterGridPage(
        title = provider.providerName,
        subtitle = resultsCount(provider.items.size),
        onBack = actions.onCloseSeeAll,
        modifier = modifier,
    ) {
        PagedPosterGrid(
            items = provider.items,
            canLoadMore = provider.canLoadMore,
            isLoadingMore = provider.fetchingNextPage,
            loadMoreFailed = provider.nextPageError,
            onLoadMore = { actions.onLoadMore(provider.providerId) },
            onRetry = { actions.onRetryLoadMore(provider.providerId) },
            onItemClick = actions.onOpenItem,
            itemKey = { it.key },
            focusFirstItem = true,
        )
    }
}
