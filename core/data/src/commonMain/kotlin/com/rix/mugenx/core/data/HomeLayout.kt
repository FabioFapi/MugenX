package com.rix.mugenx.core.data

import com.rix.mugenx.core.model.CatalogNode
import com.rix.mugenx.core.model.HomeSectionDef
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.PagedResult
import com.rix.mugenx.core.model.SearchQuery
import com.rix.mugenx.core.network.SettingsRepository
import com.rix.mugenx.core.providerapi.ContentProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * The rows of Home as the user arranged them: which ones, in what order, under what name. They are
 * the user's own rows ([OwnRow]), the sections of the source and the catalog categories added as
 * sections. Order, names and added categories belong to one source; hiding an own row applies to
 * every source. Without choices the order is the default one ([arrangeRows]); sections the source
 * adds later go at the end, and the ones it stops offering keep their place in case they return.
 *
 * An APK extension's filters are known only by their position, which an update may change: its
 * filter shelves and the added categories are therefore remembered by name and looked up again
 * every time. One that is no longer there is not shown, rather than showing something else.
 *
 * An added category is a section whose id carries its filters ([sectionPage]), so its first titles
 * and its "See all" page load like those of any other section.
 */

enum class OwnRow(val key: String) {
    CONTINUE_WATCHING("own:continue-watching"),
    NEW_EPISODES("own:new-episodes"),
    AIRING_TODAY("own:airing-today"),
    PLAN_TO_WATCH("own:plan-to-watch"),
}

@Serializable
data class CategoryStep(val id: String, val label: String)

sealed interface HomeLayoutRow {
    val key: String
    val enabled: Boolean

    data class Own(val row: OwnRow, override val enabled: Boolean) : HomeLayoutRow {
        override val key: String get() = row.key
    }

    data class Section(
        override val key: String,
        val name: String,
        val customTitle: String? = null,
        override val enabled: Boolean = true,
        val def: HomeSectionDef? = null,
        val category: List<CategoryStep> = emptyList(),
    ) : HomeLayoutRow {
        val title: String get() = customTitle ?: name
        val added: Boolean get() = category.isNotEmpty()

        fun shows(path: List<CategoryStep>): Boolean =
            if (added) categoryKey(category) == categoryKey(path) else name.equals(path.lastOrNull()?.label, ignoreCase = true)
    }
}

@Serializable
internal data class SavedHomeRow(
    val key: String,
    val name: String = "",
    val title: String? = null,
    val enabled: Boolean = true,
    val category: List<CategoryStep> = emptyList(),
)

data class HomeLayout internal constructor(internal val saved: List<SavedHomeRow>, internal val hiddenRows: Set<String>)

class HomeLayoutRepository(
    private val settings: SettingsRepository,
    private val aggregator: ProviderAggregator,
) {
    val hiddenOwnRows: Flow<Set<OwnRow>> = settings.preferences
        .map { preferences -> OwnRow.entries.filter { it.key in preferences.hiddenHomeRows }.toSet() }
        .distinctUntilChanged()

    fun observe(providerId: String): Flow<HomeLayout> = settings.preferences
        .map { HomeLayout(decode(it.homeLayouts[providerId]), it.hiddenHomeRows) }
        .distinctUntilChanged()

    suspend fun rows(providerId: String, layout: HomeLayout, defs: List<HomeSectionDef>): List<HomeLayoutRow> =
        arrangeRows(layout, defs, catalogFor(providerId, layout.saved))

    suspend fun edit(providerId: String, defs: List<HomeSectionDef>, change: (List<HomeLayoutRow>) -> List<HomeLayoutRow>) {
        settings.updateHomeLayout(providerId) { text ->
            encode(change(arrangeRows(HomeLayout(decode(text), emptySet()), defs, emptyList())))
        }
    }

    suspend fun setOwnRowShown(row: OwnRow, shown: Boolean) =
        settings.updateHiddenHomeRows { if (shown) it - row.key else it + row.key }

    suspend fun reset(providerId: String) {
        settings.updateHomeLayout(providerId) { null }
        settings.updateHiddenHomeRows { emptySet() }
    }

    suspend fun setCategoryShown(providerId: String, path: List<CategoryStep>, shown: Boolean) =
        edit(providerId, aggregator.homeSectionDefs(providerId)) { it.withCategory(path, shown) }

    private suspend fun catalogFor(providerId: String, saved: List<SavedHomeRow>): List<CatalogNode> =
        if (saved.any { it.category.isNotEmpty() }) aggregator.catalogOf(providerId)?.nodes.orEmpty() else emptyList()
}

internal fun arrangeRows(layout: HomeLayout, defs: List<HomeSectionDef>, catalog: List<CatalogNode>): List<HomeLayoutRow> {
    val own = OwnRow.entries.map { HomeLayoutRow.Own(it, enabled = it.key !in layout.hiddenRows) }.associateBy { it.key }
    val sections = defs.map { HomeLayoutRow.Section(key = it.rowKey(), name = it.title, def = it) }.distinctBy { it.key }
    val default = buildList {
        add(own.getValue(OwnRow.CONTINUE_WATCHING.key))
        add(own.getValue(OwnRow.NEW_EPISODES.key))
        addAll(sections.take(1))
        add(own.getValue(OwnRow.AIRING_TODAY.key))
        add(own.getValue(OwnRow.PLAN_TO_WATCH.key))
        addAll(sections.drop(1))
    }
    if (layout.saved.isEmpty()) return default
    val byKey = sections.associateBy { it.key }
    val arranged = layout.saved.distinctBy { it.key }.mapNotNull { row ->
        own[row.key] ?: when {
            row.key.startsWith(OWN_PREFIX) -> null
            row.category.isNotEmpty() -> HomeLayoutRow.Section(row.key, row.category.last().label, row.title, row.enabled, categoryDef(row, catalog), row.category)
            else -> byKey[row.key]?.copy(customTitle = row.title, enabled = row.enabled)
                ?: HomeLayoutRow.Section(row.key, row.name, row.title, row.enabled)
        }
    }
    val known = arranged.mapTo(mutableSetOf()) { it.key }
    return arranged + default.filter { it.key !in known }
}

internal fun List<HomeLayoutRow>.withCategory(path: List<CategoryStep>, shown: Boolean): List<HomeLayoutRow> {
    if (path.isEmpty()) return this
    val matching = filterIsInstance<HomeLayoutRow.Section>().filter { it.shows(path) }
    return when {
        !shown -> mapNotNull { row ->
            if (row !is HomeLayoutRow.Section || row !in matching) row else if (row.added) null else row.copy(enabled = false)
        }
        matching.any { it.enabled } -> this
        matching.isNotEmpty() -> map { if (it === matching.first()) matching.first().copy(enabled = true) else it }
        else -> this + HomeLayoutRow.Section(key = categoryKey(path), name = path.last().label, category = path)
    }
}

private fun encode(rows: List<HomeLayoutRow>): String = json.encodeToString(
    ListSerializer(SavedHomeRow.serializer()),
    rows.map { row ->
        when (row) {
            is HomeLayoutRow.Own -> SavedHomeRow(row.key)
            is HomeLayoutRow.Section -> SavedHomeRow(row.key, row.name, row.customTitle, row.enabled, row.category)
        }
    },
)

private fun decode(text: String?): List<SavedHomeRow> =
    text?.let { runCatching { json.decodeFromString(ListSerializer(SavedHomeRow.serializer()), it) }.getOrNull() }.orEmpty()

private fun HomeSectionDef.rowKey(): String = if (id.startsWith(FILTER_SHELF_PREFIX)) "shelf:$title" else "section:$id"

private fun categoryKey(path: List<CategoryStep>): String = "category:" + path.joinToString("/") { it.label }

private fun categoryDef(row: SavedHomeRow, catalog: List<CatalogNode>): HomeSectionDef? {
    var nodes = catalog
    val filters = mutableMapOf<String, Set<String>>()
    row.category.forEach { step ->
        val node = nodes.firstOrNull { it.id == step.id && it.label == step.label } ?: nodes.firstOrNull { it.label == step.label } ?: return null
        filters += node.filters
        nodes = node.children
    }
    if (filters.isEmpty()) return null
    return HomeSectionDef(CATEGORY_SECTION_PREFIX + json.encodeToString(CategoryFilters.serializer(), CategoryFilters(filters)), row.title ?: row.category.last().label)
}

@Serializable
private data class CategoryFilters(val filters: Map<String, Set<String>>)

internal suspend fun ContentProvider.sectionPage(sectionId: String, page: Int): PagedResult<MediaItem> {
    if (!sectionId.startsWith(CATEGORY_SECTION_PREFIX)) return loadHomeSection(sectionId, page)
    val filters = json.decodeFromString(CategoryFilters.serializer(), sectionId.removePrefix(CATEGORY_SECTION_PREFIX)).filters
    return search(SearchQuery(text = "", page = page, filters = filters))
}

private val json = Json { ignoreUnknownKeys = true }

private const val OWN_PREFIX = "own:"
private const val FILTER_SHELF_PREFIX = "filter:"
private const val CATEGORY_SECTION_PREFIX = "catalog-category:"
