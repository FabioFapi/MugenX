package com.rix.mugenx.feature.search.catalog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.data.ProviderAggregator
import com.rix.mugenx.core.data.catalogPath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** A category of the catalog and its subcategories, found again in the source's catalog by path. */

data class CatalogNodeRef(val providerId: String, val path: List<String>)

class CatalogNodeViewModel(
    ref: CatalogNodeRef,
    aggregator: ProviderAggregator,
) : ViewModel() {

    private val state = MutableStateFlow<CatalogNodeUiState>(CatalogNodeUiState.Loading)
    val uiState: StateFlow<CatalogNodeUiState> = state.asStateFlow()

    init {
        viewModelScope.launch {
            val catalog = aggregator.catalogOf(ref.providerId)
            val path = catalog?.let { catalogPath(it.nodes, ref.path) }
            state.value = if (catalog == null || path.isNullOrEmpty()) {
                CatalogNodeUiState.Missing
            } else {
                CatalogNodeUiState.Ready(path)
            }
        }
    }
}
