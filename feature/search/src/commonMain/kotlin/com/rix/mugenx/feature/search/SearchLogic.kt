package com.rix.mugenx.feature.search

import com.rix.mugenx.core.model.Person
import com.rix.mugenx.core.data.ProviderSearchResult
import com.rix.mugenx.core.data.SearchableProvider
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.PagedResult
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.UiText

/**
 * Pure search logic, free of Android dependencies: the state transitions of the screen (typing,
 * starting a search, going back), interleaving of provider pages, top result selection,
 * suggestion texts and type filtering.
 */

const val MIN_SUGGESTION_QUERY_LENGTH = 2
const val MAX_SUGGESTION_TEXTS = 5
const val MAX_SUGGESTION_ITEMS = 6

fun <T> roundRobin(lists: List<List<T>>): List<T> = buildList {
    val maxSize = lists.maxOfOrNull { it.size } ?: 0
    for (index in 0 until maxSize) {
        for (list in lists) list.getOrNull(index)?.let(::add)
    }
}

fun interleavePages(providers: List<ProviderResults>): List<MediaItem> {
    val maxPages = providers.maxOfOrNull { it.pages.size } ?: 0
    val seen = HashSet<String>()
    return buildList {
        for (page in 0 until maxPages) {
            roundRobin(providers.map { it.pages.getOrNull(page).orEmpty() })
                .forEach { if (seen.add(it.key)) add(it) }
        }
    }
}

fun pickTopResult(query: String, items: List<MediaItem>): MediaItem? {
    if (items.isEmpty()) return null
    val q = query.trim().lowercase()
    if (q.isEmpty()) return items.first()
    return items.firstOrNull { it.title.trim().lowercase() == q }
        ?: items.firstOrNull { it.title.trim().lowercase().startsWith(q) }
        ?: items.firstOrNull { it.title.lowercase().contains(q) }
        ?: items.first()
}

fun buildSuggestionTexts(
    query: String,
    history: List<String>,
    items: List<MediaItem>,
    max: Int = MAX_SUGGESTION_TEXTS,
): List<String> {
    val q = query.trim()
    if (q.isEmpty()) return emptyList()
    val fromHistory = history.filter { it.startsWith(q, ignoreCase = true) }
    val fromTitles = items.map { it.title.trim() }.filter { it.contains(q, ignoreCase = true) }
    return (fromHistory + fromTitles)
        .distinctBy { it.lowercase() }
        .take(max)
        .ifEmpty { listOf(q) }
}

fun ProviderResults.filteredBy(type: MediaType?): ProviderResults =
    if (type == null) this else copy(pages = pages.map { page -> page.filter { it.type == type } })

fun ProviderResults.withPage(page: PagedResult<MediaItem>): ProviderResults {
    val known = items.mapTo(HashSet()) { it.key }
    val fresh = page.items.filter { known.add(it.key) }
    return copy(
        status = ProviderStatus.Loaded,
        pages = pages + listOf(fresh),
        hasMore = page.hasMore && fresh.isNotEmpty(),
        fetchingNextPage = false,
        nextPageError = false,
    )
}

fun List<ProviderResults>.withFirstPage(result: ProviderSearchResult): List<ProviderResults> {
    val base = firstOrNull { it.providerId == result.providerId }
        ?: ProviderResults(result.providerId, result.providerName)
    val updated = result.result.fold(
        onSuccess = { page -> base.copy(pages = emptyList(), status = ProviderStatus.Loaded).withPage(page) },
        onFailure = { error -> base.copy(status = ProviderStatus.Failed(UiText.from(error, Res.string.search_provider_failed))) },
    )
    return if (any { it.providerId == result.providerId }) {
        map { if (it.providerId == result.providerId) updated else it }
    } else {
        this + updated
    }
}

inline fun List<ProviderResults>.updateProvider(
    providerId: String,
    transform: (ProviderResults) -> ProviderResults,
): List<ProviderResults> = map { if (it.providerId == providerId) transform(it) else it }

fun namesATitle(query: String, items: List<MediaItem>): Boolean =
    items.any { it.title.trim().equals(query.trim(), ignoreCase = true) }

fun SearchUiState.withPeople(found: List<Person>): SearchUiState = copy(
    people = found,
    peopleLoading = false,
    peopleAwaited = false,
    peopleFirst = found.isNotEmpty() && !namesATitle(query, gridItems),
)

fun SearchUiState.untilPeople(): SearchUiState =
    if (!peopleAwaited) this else copy(providers = providers.map { ProviderResults(it.providerId, it.providerName) })

private fun SearchUiState.withoutPeople(): SearchUiState =
    copy(
        people = emptyList(),
        peopleLoading = false,
        peopleAwaited = false,
        peopleFirst = false,
    )

fun SearchUiState.withSources(sources: List<SearchableProvider>): SearchUiState {
    val gone = searchableProviders.mapTo(HashSet()) { it.id } - sources.mapTo(HashSet()) { it.id }
    if (gone.isEmpty()) return copy(searchableProviders = sources)
    return copy(
        searchableProviders = sources,
        providers = providers.filterNot { it.providerId in gone },
        suggestions = suggestions?.copy(items = suggestions.items.filterNot { it.sourceProviderId in gone }),
        seeAllProviderId = seeAllProviderId?.takeIf { it !in gone },
    )
}

fun SearchUiState.owns(serial: Long): Boolean = run?.serial == serial

fun SearchUiState.typing(text: String): SearchUiState = copy(
    query = text,
    run = null,
    suggestions = suggestions.takeIf { text.trim().length >= MIN_SUGGESTION_QUERY_LENGTH },
    suggesting = false,
    seeAllProviderId = null,
).withoutPeople()

fun SearchUiState.launching(text: String, origin: SubmitOrigin, expected: List<ProviderResults>, fetching: Boolean): SearchUiState {
    val serial = lastSerial + 1
    return copy(
        query = text,
        run = RunningSearch(text, origin, serial, fetching),
        lastSerial = serial,
        providers = expected,
        suggestions = null,
        suggesting = false,
        seeAllProviderId = null,
    ).withoutPeople()
}

fun toggleProviderSelection(selected: Set<String>, providerId: String, allIds: List<String>): Set<String> {
    val effective = selected.ifEmpty { allIds.toSet() }
    val toggled = if (providerId in effective) effective - providerId else effective + providerId
    return when {
        toggled.isEmpty() -> selected
        toggled.containsAll(allIds) -> emptySet()
        else -> toggled
    }
}

fun SearchUiState.stepBack(): SearchUiState? {
    val current = run
    return when {
        seeAllProviderId != null -> copy(seeAllProviderId = null)
        current != null -> when (current.origin) {
            SubmitOrigin.EXTERNAL -> null
            SubmitOrigin.HISTORY -> reset()
            SubmitOrigin.FIELD -> copy(run = null, seeAllProviderId = null, refocusTick = refocusTick + 1).withoutPeople()
        }
        query.isNotEmpty() -> reset()
        else -> null
    }
}

fun SearchUiState.reset(): SearchUiState = copy(
    query = "",
    run = null,
    providers = emptyList(),
    suggestions = null,
    suggesting = false,
    seeAllProviderId = null,
).withoutPeople()
