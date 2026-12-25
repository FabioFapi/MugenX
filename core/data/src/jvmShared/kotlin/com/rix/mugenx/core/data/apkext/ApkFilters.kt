package com.rix.mugenx.core.data.apkext

import com.rix.mugenx.core.model.CatalogNode
import com.rix.mugenx.core.providerapi.FilterOption
import com.rix.mugenx.core.providerapi.SearchFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList

/**
 * The search filters of an APK extension as the app's search
 * filters and catalog, and back. A filter is known by its position in the extension's list
 * ("f3"), the only stable handle it has; an option by its position in the filter ("0", "1"…):
 *  - Select: one value, the default one (no filtering) left out;
 *  - Group of CheckBox / TriState (genres, typically): several, each checked or included;
 *  - Sort: one ordering, descending.
 * Headers, separators, free text and groups of anything else are not offered.
 */

internal const val APK_BROWSE_FILTER = "browse"
internal const val APK_BROWSE_POPULAR = "popular"
internal const val APK_BROWSE_LATEST = "latest"

private fun filterId(index: Int) = "f$index"

internal fun AnimeFilterList.toSearchFilters(): List<SearchFilter> = mapIndexedNotNull { index, filter ->
    val options: List<FilterOption> = when (filter) {
        is AnimeFilter.Select<*> -> filter.values.mapIndexedNotNull { i, value ->
            FilterOption(i.toString(), value.toString()).takeIf { i != filter.state }
        }
        is AnimeFilter.Group<*> -> filter.state.mapIndexedNotNull { i, child ->
            (child as? AnimeFilter<*>)?.takeIf { it is AnimeFilter.CheckBox || it is AnimeFilter.TriState }
                ?.let { FilterOption(i.toString(), it.name) }
        }
        is AnimeFilter.Sort -> filter.values.mapIndexed { i, value -> FilterOption(i.toString(), value) }
        else -> emptyList()
    }
    val label = filter.name.trim()
    if (options.isEmpty() || label.isEmpty()) null else SearchFilter(filterId(index), label, options, multiSelect = filter is AnimeFilter.Group<*>)
}

@Suppress("UNCHECKED_CAST")
internal fun AnimeFilterList.applying(chosen: Map<String, Set<String>>): AnimeFilterList {
    forEachIndexed { index, filter ->
        val options = chosen[filterId(index)]?.mapNotNull { it.toIntOrNull() }?.takeIf { it.isNotEmpty() } ?: return@forEachIndexed
        when (filter) {
            is AnimeFilter.Select<*> -> options.first().takeIf { it in filter.values.indices }?.let { filter.state = it }
            is AnimeFilter.Group<*> -> options.forEach { i ->
                when (val child = filter.state.getOrNull(i)) {
                    is AnimeFilter.CheckBox -> child.state = true
                    is AnimeFilter.TriState -> child.state = AnimeFilter.TriState.STATE_INCLUDE
                    else -> Unit
                }
            }
            is AnimeFilter.Sort -> options.first().takeIf { it in filter.values.indices }?.let {
                (filter as AnimeFilter<AnimeFilter.Sort.Selection?>).state = AnimeFilter.Sort.Selection(it, ascending = false)
            }
            else -> Unit
        }
    }
    return this
}

internal fun AnimeFilterList.toCatalogNodes(): List<CatalogNode> =
    toSearchFilters().filter { filter -> this[filter.id.removePrefix("f").toInt()] !is AnimeFilter.Sort }.map { filter ->
        CatalogNode(
            id = filter.id,
            label = filter.label,
            children = filter.options.map { CatalogNode(it.id, it.label, mapOf(filter.id to setOf(it.id))) },
        )
    }

internal class FilterShelf(
    val label: String,
    val filters: Map<String, Set<String>>,
    val version: String? = null,
) {
    val sectionId: String
        get() = SHELF_PREFIX + filters.entries.joinToString(PAIR_SEPARATOR) { (filter, options) -> "$filter=${options.joinToString(OPTION_SEPARATOR)}" }
}

private const val SHELF_PREFIX = "filter:"
private const val PAIR_SEPARATOR = ","
private const val OPTION_SEPARATOR = "+"

internal fun filtersOfSection(sectionId: String): Map<String, Set<String>>? {
    if (!sectionId.startsWith(SHELF_PREFIX)) return null
    val pairs = sectionId.removePrefix(SHELF_PREFIX).split(PAIR_SEPARATOR).map { pair ->
        val (filter, options) = pair.split('=', limit = 2).takeIf { it.size == 2 } ?: return null
        filter to options.split(OPTION_SEPARATOR).filter { it.isNotEmpty() }.toSet()
    }
    return pairs.toMap().takeIf { it.isNotEmpty() }
}

internal fun AnimeFilterList.toHomeShelves(maxGenres: Int = MAX_GENRE_SHELVES): List<FilterShelf> {
    val filters = toSearchFilters()
    val ordering = popularOrdering(filters)
    fun shelf(label: String, filterId: String, optionId: String) =
        FilterShelf(label, mapOf(filterId to setOf(optionId)) + listOfNotNull(ordering).filter { it.first != filterId }.toMap().mapValues { setOf(it.value) })

    val genreFilter = filters
        .filter { !isSort(it.id) && it.options.size >= MIN_GENRE_OPTIONS }
        .maxWithOrNull(compareBy({ filter -> filter.options.count { normalized(it.label) in GENRE_RANK } }, { it.multiSelect }, { it.options.size }))
    val genres = genreFilter?.options
        ?.mapNotNull { option -> GENRE_RANK[normalized(option.label)]?.let { rank -> rank to option } }
        ?.sortedBy { it.first }
        ?.distinctBy { it.first }
        ?.take(maxGenres)
        ?.map { (_, option) -> shelf(option.label, genreFilter.id, option.id) }
        .orEmpty()
    val movies = filters
        .filter { !it.multiSelect && !isSort(it.id) }
        .firstNotNullOfOrNull { filter ->
            filter.options.firstOrNull { normalized(it.label) in MOVIE_LABELS }?.let { shelf(it.label, filter.id, it.id) }
        }
    return genres + listOfNotNull(movies)
}

internal fun AnimeFilterList.toDubShelf(language: String): FilterShelf? {
    val filters = toSearchFilters()
    val own = DUB_LANGUAGES[language.substringBefore('-').lowercase()] ?: return null
    val (filter, option) = filters.filterNot { isSort(it.id) }.firstNotNullOfOrNull { filter ->
        val languages = LANGUAGE_FILTER_NAMES.any { it in normalized(filter.label) }
        filter.options.firstOrNull { option ->
            val label = normalized(option.label)
            label in DUB_LABELS || (languages && versionOf(label) == own)
        }?.let { filter to it }
    } ?: return null
    val ordering = popularOrdering(filters)?.takeIf { it.first != filter.id }
    return FilterShelf(option.label, mapOf(filter.id to setOf(option.id)) + listOfNotNull(ordering).associate { it.first to setOf(it.second) }, own)
}

private val DUB_LANGUAGES = mapOf("it" to "ITA", "de" to "GER", "fr" to "VF", "es" to "LAT", "pt" to "DUB")

private val LANGUAGE_FILTER_NAMES = listOf("audio", "áudio", "lingua", "langue", "sprache", "idioma", "language")

private val DUB_LABELS = setOf("doppiato", "doppiati", "ger dub", "animes vf", "dublado", "dublados", "latino", "anime latino")

private fun AnimeFilterList.isSort(filterId: String) = this[filterId.removePrefix("f").toInt()] is AnimeFilter.Sort

private fun popularOrdering(filters: List<com.rix.mugenx.core.providerapi.SearchFilter>): Pair<String, String>? =
    POPULAR_ORDERING_NAMES.firstNotNullOfOrNull { names ->
        filters.filter { !it.multiSelect }.firstNotNullOfOrNull { filter ->
            filter.options.firstOrNull { option -> normalized(option.label).let { label -> names.any { it in label } } }
                ?.let { filter.id to it.id }
        }
    }

private fun normalized(label: String) = label.trim().lowercase()

internal const val MAX_GENRE_SHELVES = 6

private const val MIN_GENRE_OPTIONS = 8

private val GENRE_FAMILIES: List<Set<String>> = listOf(
    setOf("action", "azione", "acción", "accion", "ação", "acao", "aktion"),
    setOf("comedy", "commedia", "comedia", "comédie", "comedie", "comédia", "komödie", "komodie"),
    setOf("romance", "romantico", "romántico", "romantique", "romântico", "romantik"),
    setOf("fantasy", "fantasia", "fantasía", "fantastique", "fantastik"),
    setOf("adventure", "avventura", "aventura", "aventure", "abenteuer"),
    setOf("drama", "dramma", "drame"),
    setOf("sci-fi", "scifi", "sci fi", "science fiction", "science-fiction", "fantascienza", "ciencia ficción", "ciencia ficcion", "ficção científica", "ficcao cientifica"),
    setOf("horror", "orrore", "terror", "horreur", "épouvante"),
    setOf("mystery", "mistero", "misterio", "mistério", "mystère", "mystere", "mysterie"),
    setOf("slice of life", "vita quotidiana", "recuentos de la vida", "tranche de vie", "alltagsleben"),
    setOf("supernatural", "soprannaturale", "sobrenatural", "surnaturel", "übernatürlich"),
    setOf("sports", "sport", "deportes", "esportes"),
)

private val GENRE_RANK: Map<String, Int> =
    GENRE_FAMILIES.flatMapIndexed { rank, names -> names.map { it to rank } }.toMap()

private val MOVIE_LABELS = setOf("movie", "movies", "film", "films", "filme", "filmes", "película", "películas", "pelicula", "peliculas")

private val POPULAR_ORDERING_NAMES: List<List<String>> = listOf(
    listOf("popular", "popolar", "beliebt", "trending", "tendenc"),
    listOf("most viewed", "most watched", "più visti", "piu visti", "más vistos", "mas vistos", "plus vus", "meistgesehen", "mais vistos"),
)
