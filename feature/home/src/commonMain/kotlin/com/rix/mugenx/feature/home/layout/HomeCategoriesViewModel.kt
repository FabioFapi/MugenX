package com.rix.mugenx.feature.home.layout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.data.CategoryStep
import com.rix.mugenx.core.data.HomeLayoutRepository
import com.rix.mugenx.core.data.HomeLayoutRow
import com.rix.mugenx.core.data.ProviderAggregator
import com.rix.mugenx.core.model.CatalogNode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The catalog categories of a source that can become Home sections, and the ones already in Home. */

data class HomeCategoriesUiState(val nodes: List<CatalogNode>, val shown: List<HomeLayoutRow.Section>)

class HomeCategoriesViewModel(
    private val providerId: String,
    private val layouts: HomeLayoutRepository,
    aggregator: ProviderAggregator,
) : ViewModel() {

    val uiState: StateFlow<HomeCategoriesUiState?> = flow {
        val nodes = aggregator.catalogOf(providerId)?.nodes.orEmpty()
        val defs = aggregator.homeSectionDefs(providerId)
        emitAll(
            layouts.observe(providerId).map { layout ->
                HomeCategoriesUiState(nodes, layouts.rows(providerId, layout, defs).filterIsInstance<HomeLayoutRow.Section>().filter { it.enabled })
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setShown(path: List<CatalogNode>, shown: Boolean) {
        viewModelScope.launch { layouts.setCategoryShown(providerId, path.map { CategoryStep(it.id, it.label) }, shown) }
    }
}
