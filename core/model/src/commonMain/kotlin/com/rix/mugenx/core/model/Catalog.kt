package com.rix.mugenx.core.model

/**
 * A provider's catalog (API v6): categories to browse without typing, as a tree. Browsing a
 * category is a search with no text and the category's filters, merged with those of the
 * categories above it (a child's value replaces its parent's for the same filter id), so
 * "Film" {type=movie} › "Azione" {genre=1} searches type=movie and genre=1.
 */
data class CatalogNode(
    val id: String,
    val label: String,
    val filters: Map<String, Set<String>> = emptyMap(),
    val children: List<CatalogNode> = emptyList(),
)

data class ProviderCatalog(
    val nodes: List<CatalogNode>,
    val browseAll: Boolean = false,
)
