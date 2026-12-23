package com.rix.mugenx.feature.search.catalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.data.ProviderAggregator
import com.rix.mugenx.core.data.SelectedSourceRepository
import com.rix.mugenx.core.model.ProviderCatalog
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Catalog of the source selected for Home (the same setting and rule, through
 * [SelectedSourceRepository]): switching the source here switches it on Home and vice versa.
 */
class CatalogViewModel(
    private val aggregator: ProviderAggregator,
    private val selectedSource: SelectedSourceRepository,
) : ViewModel() {

    private val reloads = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<CatalogUiState> = combine(selectedSource.sources, selectedSource.selectedSourceId, reloads) { sources, id, _ ->
        sources to sources.firstOrNull { it.id == id }
    }.flatMapLatest { (sources, selected) ->
        if (selected == null) {
            flowOf<CatalogUiState>(CatalogUiState.NoSources)
        } else {
            channelFlow<CatalogUiState> {
                val loading = async { aggregator.catalogOf(selected.id) }
                if (withTimeoutOrNull(SKELETON_DELAY_MS) { loading.await() } == null) {
                    send(CatalogUiState.Ready(sources, selected, catalog = null))
                }
                send(CatalogUiState.Ready(sources, selected, catalog = loading.await() ?: ProviderCatalog(nodes = emptyList())))
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CatalogUiState.Loading)

    fun selectSource(providerId: String) = selectedSource.select(providerId)

    fun reload() = reloads.update { it + 1 }

    private companion object {
        const val SKELETON_DELAY_MS = 150L
    }
}
