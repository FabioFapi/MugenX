package com.rix.mugenx.core.data

import com.rix.mugenx.core.model.CatalogNode
import com.rix.mugenx.core.providerapi.FilterOption
import com.rix.mugenx.core.providerapi.SearchFilter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CatalogTest {

    private val nodes = listOf(
        CatalogNode(
            id = "movie",
            label = "Film",
            filters = mapOf("type" to setOf("movie")),
            children = listOf(
                CatalogNode("action", "Azione", mapOf("genre" to setOf("1"))),
                CatalogNode("tv-only", "Solo TV", mapOf("type" to setOf("tv"))),
            ),
        ),
    )

    @Test
    fun `senza catalogo proprio ogni filtro e una categoria e ogni opzione una sottocategoria`() {
        val catalog = catalogFromFilters(
            listOf(
                SearchFilter("type", "Tipo", listOf(FilterOption("tv", "TV"), FilterOption("movie", "Film"))),
                SearchFilter("empty", "Vuoto", emptyList()),
            ),
        )
        assertEquals(listOf("type"), catalog.nodes.map { it.id })
        assertEquals(emptyMap(), catalog.nodes.single().filters)
        assertEquals(listOf(mapOf("type" to setOf("tv")), mapOf("type" to setOf("movie"))), catalog.nodes.single().children.map { it.filters })
        assertEquals(false, catalog.browseAll)
    }

    @Test
    fun `i filtri di un percorso si sommano e il figlio sostituisce il padre`() {
        assertEquals(
            mapOf("type" to setOf("movie"), "genre" to setOf("1")),
            catalogPath(nodes, listOf("movie", "action"))!!.mergedFilters(),
        )
        assertEquals(mapOf("type" to setOf("tv")), catalogPath(nodes, listOf("movie", "tv-only"))!!.mergedFilters())
    }

    @Test
    fun `un percorso che non esiste piu da null`() {
        assertNull(catalogPath(nodes, listOf("movie", "romance")))
        assertNull(catalogPath(nodes, listOf("series")))
    }
}
