package com.rix.mugenx.core.data.apkext

import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import kotlin.test.Test
import kotlin.test.assertEquals

class ApkFiltersTest {

    private class TypeFilter : AnimeFilter.Select<String>("Tipo", arrayOf("Tutti", "TV", "Film"))
    private class Genre(name: String) : AnimeFilter.CheckBox(name)
    private class GenreFilter : AnimeFilter.Group<Genre>("Generi", listOf(Genre("Azione"), Genre("Romance")))
    private class Excluded(name: String) : AnimeFilter.TriState(name)
    private class TagFilter : AnimeFilter.Group<Excluded>("Tag", listOf(Excluded("Isekai")))
    private class Order : AnimeFilter.Sort("Ordine", arrayOf("Nome", "Voto"))
    private class Title : AnimeFilter.Text("Titolo")
    private class Note : AnimeFilter.Header("Nota")

    private fun filters() = AnimeFilterList(Note(), TypeFilter(), GenreFilter(), TagFilter(), Order(), Title())

    @Test
    fun `filtri dell'estensione come filtri di ricerca`() {
        val search = filters().toSearchFilters()
        assertEquals(listOf("f1", "f2", "f3", "f4"), search.map { it.id })
        assertEquals(listOf("TV", "Film"), search[0].options.map { it.label })
        assertEquals(false, search[0].multiSelect)
        assertEquals(listOf("Azione", "Romance"), search[1].options.map { it.label })
        assertEquals(true, search[1].multiSelect)
    }

    @Test
    fun `il catalogo lascia fuori gli ordinamenti`() {
        val nodes = filters().toCatalogNodes()
        assertEquals(listOf("Tipo", "Generi", "Tag"), nodes.map { it.label })
        assertEquals(mapOf("f2" to setOf("1")), nodes[1].children[1].filters)
    }

    @Test
    fun `le scelte arrivano all'estensione`() {
        val list = filters().applying(mapOf("f1" to setOf("2"), "f2" to setOf("1"), "f3" to setOf("0"), "f4" to setOf("1")))
        assertEquals(2, (list[1] as TypeFilter).state)
        assertEquals(listOf(false, true), (list[2] as GenreFilter).state.map { it.state })
        assertEquals(AnimeFilter.TriState.STATE_INCLUDE, (list[3] as TagFilter).state.single().state)
        assertEquals(AnimeFilter.Sort.Selection(1, ascending = false), (list[4] as Order).state)
    }

    private class Genres(vararg names: String) : AnimeFilter.Group<Genre>("Genere", names.map { Genre(it) })
    private class Kind(vararg values: String) : AnimeFilter.Select<String>("Tipo", arrayOf("Qualsiasi", *values))
    private class OrderBy(vararg values: String) : AnimeFilter.Select<String>("Ordina per", arrayOf("Qualsiasi", *values))

    private val siteGenres = arrayOf("Action", "Adventure", "Avant Garde", "Boys Love", "Comedy", "Demons", "Drama", "Ecchi", "Romance", "Fantasy")

    @Test
    fun `gli scaffali della Home sono i generi noti, non i primi della lista`() {
        val shelves = AnimeFilterList(Genres(*siteGenres), Kind("TV", "Movie", "OVA")).toHomeShelves()
        assertEquals(listOf("Action", "Comedy", "Romance", "Fantasy", "Adventure", "Drama", "Movie"), shelves.map { it.label })
        assertEquals(
            listOf(mapOf("f0" to setOf("0")), mapOf("f0" to setOf("4")), mapOf("f0" to setOf("8")), mapOf("f1" to setOf("2"))),
            (shelves.take(3) + shelves.last()).map { it.filters },
        )
    }

    @Test
    fun `gli scaffali chiedono l'ordine per popolarita quando l'estensione lo ha`() {
        val shelves = AnimeFilterList(
            OrderBy("Lista A-Z", "Lista Z-A", "Ultime aggiunte", "Più visti", "Popolarità"),
            Genres(*siteGenres),
            Kind("TV", "Movie"),
        ).toHomeShelves()
        assertEquals(mapOf("f1" to setOf("0"), "f0" to setOf("5")), shelves.first().filters)
        assertEquals(mapOf("f2" to setOf("2"), "f0" to setOf("5")), shelves.last().filters)
    }

    @Test
    fun `i piu visti valgono quando non c'e la popolarita`() {
        val shelf = AnimeFilterList(OrderBy("Nome", "Più visti"), Genres(*siteGenres)).toHomeShelves().first()
        assertEquals(mapOf("f1" to setOf("0"), "f0" to setOf("2")), shelf.filters)
    }

    @Test
    fun `un ordinamento Sort con popolarita si usa come gli altri`() {
        class ByPopularity : AnimeFilter.Sort("Order", arrayOf("Title", "Popularity", "Rating"))
        val shelf = AnimeFilterList(ByPopularity(), Genres(*siteGenres)).toHomeShelves().first()
        assertEquals(mapOf("f1" to setOf("0"), "f0" to setOf("1")), shelf.filters)
    }

    @Test
    fun `senza un ordinamento per popolarita lo scaffale e solo il genere`() {
        val shelf = AnimeFilterList(OrderBy("Nome", "Anno"), Genres(*siteGenres)).toHomeShelves().first()
        assertEquals(mapOf("f1" to setOf("0")), shelf.filters)
    }

    @Test
    fun `i nomi di un'altra lingua valgono come quelli inglesi`() {
        val shelves = AnimeFilterList(Genres("Azione", "Avventura", "Commedia", "Dramma", "Ecchi", "Harem", "Isekai", "Mecha"), Kind("TV", "Film")).toHomeShelves()
        assertEquals(listOf("Azione", "Commedia", "Avventura", "Dramma", "Film"), shelves.map { it.label })
    }

    @Test
    fun `i generi vengono anche da un menu a scelta singola`() {
        class GenreMenu : AnimeFilter.Select<String>("Genre", arrayOf("All", *siteGenres))
        class Year : AnimeFilter.Select<String>("Year", arrayOf("All", *(1980..2026).map { "$it" }.toTypedArray()))
        val shelves = AnimeFilterList(Year(), GenreMenu()).toHomeShelves(maxGenres = 2)
        assertEquals(listOf("Action", "Comedy"), shelves.map { it.label })
        assertEquals(mapOf("f1" to setOf("1")), shelves.first().filters)
    }

    @Test
    fun `una lista con due nomi dello stesso genere ne tiene uno`() {
        val shelves = AnimeFilterList(Genres("Action", "Azione", "Comedy", "Ecchi", "Harem", "Isekai", "Mecha", "Music")).toHomeShelves()
        assertEquals(listOf("Action", "Comedy"), shelves.map { it.label })
    }

    @Test
    fun `senza generi noti non ci sono scaffali in piu`() {
        assertEquals(emptyList(), AnimeFilterList(Genres("Ecchi", "Harem", "Isekai", "Mecha", "Music", "Hentai", "Yaoi", "Yuri")).toHomeShelves())
    }

    @Test
    fun `un gruppo corto di caselle non e la lista dei generi`() {
        assertEquals(emptyList(), AnimeFilterList(Genres("Action", "Comedy", "Drama")).toHomeShelves())
    }

    @Test
    fun `il numero di generi si limita`() {
        assertEquals(2, AnimeFilterList(Genres(*siteGenres)).toHomeShelves(maxGenres = 2).size)
    }

    @Test
    fun `i film vengono da una scelta singola e non da un ordinamento`() {
        class Sorted : AnimeFilter.Sort("Ordina", arrayOf("Film", "Voto"))
        assertEquals(emptyList(), AnimeFilterList(Sorted()).toHomeShelves())
        assertEquals(listOf("Film"), AnimeFilterList(Kind("TV", "Film")).toHomeShelves().map { it.label })
    }

    @Test
    fun `l'id dello scaffale torna nei filtri di ricerca`() {
        val shelf = FilterShelf("Comedy", mapOf("f1" to setOf("4"), "f0" to setOf("5")))
        assertEquals(shelf.filters, filtersOfSection(shelf.sectionId))
        assertEquals(null, filtersOfSection("popular"))
        assertEquals(null, filtersOfSection("filter:rotto"))
        assertEquals(null, filtersOfSection("filter:"))
    }

    @Test
    fun `lo scaffale applicato all'estensione sceglie quel genere e quell'ordine`() {
        fun list() = AnimeFilterList(OrderBy("Lista A-Z", "Popolarità"), Genres(*siteGenres))
        val shelf = list().toHomeShelves().first { it.label == "Comedy" }
        val applied = list().applying(filtersOfSection(shelf.sectionId)!!)
        assertEquals("Comedy", (applied[1] as Genres).state.single { it.state }.name)
        assertEquals(2, (applied[0] as OrderBy).state)
    }
}
