package com.rix.mugenx.feature.search.catalog

import androidx.compose.runtime.Immutable
import com.rix.mugenx.core.model.CatalogNode
import com.rix.mugenx.core.model.ProviderCatalog
import com.rix.mugenx.core.providerapi.ProviderMetadata

/**
 * Catalog states and the pages it opens: the catalog of the source selected for Home, a
 * category with its subcategories, and the titles of a category.
 */

@Immutable
sealed interface CatalogUiState {
    data object Loading : CatalogUiState

    data object NoSources : CatalogUiState

    data class Ready(
        val sources: List<ProviderMetadata>,
        val selected: ProviderMetadata,
        val catalog: ProviderCatalog?,
    ) : CatalogUiState {
        val isEmpty: Boolean get() = catalog != null && catalog.nodes.isEmpty() && !catalog.browseAll
    }
}

@Immutable
sealed interface CatalogNodeUiState {
    data object Loading : CatalogNodeUiState

    data object Missing : CatalogNodeUiState

    data class Ready(val path: List<CatalogNode>) : CatalogNodeUiState {
        val node: CatalogNode get() = path.last()
    }
}

sealed interface CatalogDestination {
    data class Node(val providerId: String, val sourceName: String, val path: List<String>, val title: String) : CatalogDestination

    data class Grid(
        val providerId: String,
        val filters: Map<String, Set<String>>,
        val title: String,
        val subtitle: String,
        val path: List<String> = emptyList(),
    ) : CatalogDestination
}

internal fun CatalogNode.destination(
    providerId: String,
    sourceName: String,
    parents: List<CatalogNode>,
): CatalogDestination {
    val path = parents + this
    return if (children.isNotEmpty()) {
        CatalogDestination.Node(providerId, sourceName, path.map { it.id }, label)
    } else {
        CatalogDestination.Grid(
            providerId = providerId,
            filters = path.fold(emptyMap()) { merged, node -> merged + node.filters },
            title = label,
            subtitle = (parents.map { it.label } + sourceName).joinToString(" · "),
            path = path.map { it.id },
        )
    }
}
