package com.rix.mugenx.feature.home.section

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
 * State of a Home section grid: first page loading and errors, paging of the following
 * pages and their errors.
 */

data class SectionRef(val providerId: String, val sectionId: String)

data class SectionGridData(
    val items: List<MediaItem>,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = true,
    val loadMoreError: UiText? = null,
)

private data class SectionGridUiState(
    val items: List<MediaItem> = emptyList(),
    val isLoading: Boolean = true,
    val hasMore: Boolean = true,
    val error: UiText? = null,
)

class SectionGridViewModel(
    private val ref: SectionRef,
    private val aggregator: ProviderAggregator,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SectionGridUiState())

    val uiState: StateFlow<LoadState<SectionGridData>> = _uiState
        .map { it.toLoadState() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, LoadState.Loading)

    private var nextPage = 1
    private var loadJob: Job? = null

    init {
        loadMore()
    }

    fun loadMore() {
        if (loadJob?.isActive == true || !_uiState.value.hasMore) return
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            runCatching { aggregator.loadHomeSectionPage(ref.providerId, ref.sectionId, nextPage) }
                .onSuccess { page ->
                    nextPage++
                    _uiState.update { state ->
                        state.copy(
                            items = (state.items + page.items).distinctBy { it.id },
                            isLoading = false,
                            hasMore = page.hasMore && page.items.isNotEmpty(),
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update { it.copy(isLoading = false, error = UiText.from(error, Res.string.error_network)) }
                }
        }
    }
}

private fun SectionGridUiState.toLoadState(): LoadState<SectionGridData> = when {
    items.isEmpty() && isLoading -> LoadState.Loading
    items.isEmpty() && error != null -> LoadState.Error(error)
    else -> LoadState.Success(SectionGridData(items, isLoadingMore = isLoading, hasMore = hasMore, loadMoreError = error))
}
