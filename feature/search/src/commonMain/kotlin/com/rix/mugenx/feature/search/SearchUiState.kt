package com.rix.mugenx.feature.search

import com.rix.mugenx.core.model.Person
import androidx.compose.runtime.Immutable
import com.rix.mugenx.core.data.SearchableProvider
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.network.ContentLayoutOption
import com.rix.mugenx.core.network.SearchResultsViewOption
import com.rix.mugenx.core.resources.UiText

/**
 * Search screen state: the text in the field, the submitted search (if any) with its
 * per-provider results, suggestions, filters, settings and open sheets or dialogs. The screen's
 * stage is derived from it: no text, text being typed, or a submitted search.
 */

enum class SearchStage {
    LANDING,

    TYPING,

    RESULTS,
}

enum class SubmitOrigin {
    FIELD,

    HISTORY,

    EXTERNAL,
}

@Immutable
data class RunningSearch(
    val text: String,
    val origin: SubmitOrigin,
    val serial: Long,
    val fetching: Boolean = true,
)

@Immutable
sealed interface ProviderStatus {
    data object Loading : ProviderStatus
    data object Loaded : ProviderStatus
    data class Failed(val message: UiText) : ProviderStatus
}

@Immutable
data class ProviderResults(
    val providerId: String,
    val providerName: String,
    val status: ProviderStatus = ProviderStatus.Loading,
    val pages: List<List<MediaItem>> = emptyList(),
    val hasMore: Boolean = false,
    val fetchingNextPage: Boolean = false,
    val nextPageError: Boolean = false,
) {
    val items: List<MediaItem> by lazy { pages.flatten() }

    val canLoadMore: Boolean
        get() = status == ProviderStatus.Loaded && hasMore && !fetchingNextPage && !nextPageError
}

@Immutable
data class SearchSuggestions(
    val query: String,
    val texts: List<String> = emptyList(),
    val items: List<MediaItem> = emptyList(),
)

@Immutable
data class SearchFilters(
    val providerIds: Set<String> = emptySet(),
    val type: MediaType? = null,
    val view: SearchResultsViewOption = SearchResultsViewOption.BY_PROVIDER,
    val providerFilters: Map<String, Map<String, Set<String>>> = emptyMap(),
)

@Immutable
data class SearchSettings(
    val suggestionsEnabled: Boolean = true,
    val showRecentItems: Boolean = true,
    val contentLayout: ContentLayoutOption = ContentLayoutOption.GRID,
)

enum class ClearTarget { HISTORY, RECENT_ITEMS }

@Immutable
data class SearchUiState(
    val query: String = "",
    val run: RunningSearch? = null,
    val lastSerial: Long = 0,
    val providers: List<ProviderResults> = emptyList(),
    val suggestions: SearchSuggestions? = null,
    val suggesting: Boolean = false,
    val history: List<String> = emptyList(),
    val recentItems: List<MediaItem> = emptyList(),
    val searchableProviders: List<SearchableProvider> = emptyList(),
    val filters: SearchFilters = SearchFilters(),
    val filterDraft: SearchFilters? = null,
    val seeAllProviderId: String? = null,
    val pendingClear: ClearTarget? = null,
    val settings: SearchSettings = SearchSettings(),
    val refocusTick: Int = 0,
    val people: List<Person> = emptyList(),
    val peopleLoading: Boolean = false,
    val peopleAwaited: Boolean = false,
    val peopleFirst: Boolean = false,
) {
    val stage: SearchStage
        get() = when {
            run != null -> SearchStage.RESULTS
            query.isNotEmpty() -> SearchStage.TYPING
            else -> SearchStage.LANDING
        }

    val fetching: Boolean get() = run?.fetching == true

    val visibleProviders: List<ProviderResults> by lazy {
        providers.map { it.filteredBy(filters.type) }
    }

    val gridItems: List<MediaItem> by lazy { interleavePages(visibleProviders) }

    val topResult: MediaItem? by lazy { pickTopResult(query, gridItems) }

    val topResultProviderName: String? by lazy {
        topResult?.let { top -> providers.firstOrNull { it.providerId == top.sourceProviderId }?.providerName }
    }

    val visibleRecentItems: List<MediaItem>
        get() = if (settings.showRecentItems) recentItems else emptyList()

    val gridItemsWithoutTop: List<MediaItem> by lazy {
        val top = topResult ?: return@lazy gridItems
        gridItems.filterNot { it.key == top.key }
    }

    val availableTypes: List<MediaType> by lazy {
        val present = providers.flatMap { it.items }.map { it.type }.toSet()
        MediaType.entries.filter { it in present || it == filters.type }
    }

    val hasAnyItem: Boolean get() = gridItems.isNotEmpty()

    val everyProviderFailed: Boolean
        get() = !fetching && people.isEmpty() && providers.isNotEmpty() && providers.all { it.status is ProviderStatus.Failed }

    val showSkeleton: Boolean
        get() = (fetching || peopleLoading) && !hasAnyItem && people.isEmpty()

    val showEmpty: Boolean
        get() = run != null && !fetching && !peopleLoading && people.isEmpty() && !everyProviderFailed && !hasAnyItem && providers.isNotEmpty()

    val showNoProviders: Boolean
        get() = run != null && !fetching && providers.isEmpty()

    val fetchingNextPage: Boolean get() = providers.any { it.fetchingNextPage }
    val nextPageError: Boolean get() = !fetchingNextPage && providers.any { it.nextPageError }
    val canLoadMore: Boolean get() = providers.any { it.canLoadMore }

    val showBarProgress: Boolean
        get() = if (run != null) fetching else suggesting

    val suggestionTexts: List<String> by lazy {
        suggestions?.texts?.takeIf { it.isNotEmpty() } ?: listOfNotNull(query.trim().takeIf { it.isNotEmpty() })
    }

    val suggestionItems: List<MediaItem> get() = suggestions?.items.orEmpty()

    val handlesBack: Boolean get() = stepBack() != null

    val seeAllProvider: ProviderResults? by lazy {
        seeAllProviderId?.let { id -> visibleProviders.firstOrNull { it.providerId == id } }
    }
}

val MediaItem.key: String get() = "$sourceProviderId/$id"
