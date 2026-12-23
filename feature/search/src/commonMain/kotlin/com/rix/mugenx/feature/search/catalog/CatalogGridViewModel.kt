package com.rix.mugenx.feature.search.catalog

import kotlinx.coroutines.CancellationException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.data.ProviderAggregator
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.UiText
import com.rix.mugenx.core.ui.state.LoadState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Titles of a catalog category: the source's search with no text and the category's filters,
 * loaded a page at a time.
 */

data class CatalogGridRef(val providerId: String, val filters: Map<String, Set<String>>)

data class CatalogGridData(
    val items: List<MediaItem>,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = true,
    val loadMoreError: UiText? = null,
)

private data class GridPaging(
    val items: List<MediaItem> = emptyList(),
    val isLoading: Boolean = true,
    val hasMore: Boolean = true,
    val error: UiText? = null,
)

class CatalogGridViewModel(
    private val ref: CatalogGridRef,
    private val aggregator: ProviderAggregator,
) : ViewModel() {

    private val paging = MutableStateFlow(GridPaging())

    val uiState: StateFlow<LoadState<CatalogGridData>> = paging
        .map { it.toLoadState() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, LoadState.Loading)

    private var nextPage = 1
    private var loadJob: Job? = null

    fun onShown() {
        if (paging.value.items.isEmpty() && paging.value.error == null) loadMore()
    }

    fun onHidden() {
        if (loadJob?.isActive != true) return
        loadJob?.cancel()
        loadJob = null
        paging.update { it.copy(isLoading = it.items.isEmpty()) }
    }

    fun loadMore() {
        if (loadJob?.isActive == true || !paging.value.hasMore) return
        loadJob = viewModelScope.launch {
            paging.update { it.copy(isLoading = true, error = null) }
            runCatching { aggregator.browse(ref.providerId, ref.filters, nextPage) }
                .onSuccess { page ->
                    nextPage++
                    paging.update { state ->
                        state.copy(
                            items = (state.items + page.items).distinctBy { it.id },
                            isLoading = false,
                            hasMore = page.hasMore && page.items.isNotEmpty(),
                        )
                    }
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    paging.update { it.copy(isLoading = false, error = UiText.from(error, Res.string.error_network)) }
                }
        }
    }
}

private fun GridPaging.toLoadState(): LoadState<CatalogGridData> = when {
    items.isEmpty() && isLoading -> LoadState.Loading
    items.isEmpty() && error != null -> LoadState.Error(error)
    items.isEmpty() -> LoadState.Error(UiText.Res(Res.string.catalog_category_empty))
    else -> LoadState.Success(CatalogGridData(items, isLoadingMore = isLoading, hasMore = hasMore, loadMoreError = error))
}
