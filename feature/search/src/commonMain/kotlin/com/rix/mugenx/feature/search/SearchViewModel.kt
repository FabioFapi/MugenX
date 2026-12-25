package com.rix.mugenx.feature.search

import com.rix.mugenx.core.data.people.PeopleRepository
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.data.ProviderAggregator
import com.rix.mugenx.core.data.ProviderSearchResult
import com.rix.mugenx.core.data.RecentSearchItemsRepository
import com.rix.mugenx.core.data.SearchHistoryRepository
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.SearchQuery
import com.rix.mugenx.core.network.AppPreferences
import com.rix.mugenx.core.network.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Search ViewModel. Owns the text of the search field ([field]) and a single UI state; the field
 * is the only input for typing, while submitting, picking from the history or going back write the
 * text into it. Background work runs in named slots (suggestions, the search, the paging of each
 * provider): starting a slot cancels what was running there, and results of a search that is no
 * longer on screen are ignored through its serial. The results wait a moment for the people of the
 * search, so that these do not come later and move what is being clicked. Also manages history, recent items and filters.
 */

private const val SUGGESTIONS_DEBOUNCE_MS = 300L
private const val PEOPLE_HEAD_START_MS = 800L
private const val SLOT_SUGGEST = "suggest"
private const val SLOT_SEARCH = "search"
private const val SLOT_PEOPLE = "people"
private fun pagingSlot(providerId: String) = "page:$providerId"

class SearchViewModel(
    private val aggregator: ProviderAggregator,
    private val searchHistoryRepository: SearchHistoryRepository,
    private val recentItemsRepository: RecentSearchItemsRepository,
    private val settingsRepository: SettingsRepository,
    private val people: PeopleRepository,
) : ViewModel() {

    private val state = MutableStateFlow(SearchUiState().withPreferences(settingsRepository.preferences.value))
    val uiState: StateFlow<SearchUiState> = state.asStateFlow()

    val field = TextFieldState()

    private val tasks = TaskSlots(viewModelScope)

    private var preview: SuggestionPreview? = null

    private var externalQueryHandled = false

    private var openFocusTaken = false

    fun takeOpenFocus(): Boolean {
        if (openFocusTaken) return false
        openFocusTaken = true
        return true
    }

    init {
        viewModelScope.launch {
            snapshotFlow { field.text }
                .map(CharSequence::toString)
                .distinctUntilChanged()
                .collect(::onQueryChange)
        }
        viewModelScope.launch {
            searchHistoryRepository.observeRecent().collect { history -> state.update { it.copy(history = history) } }
        }
        viewModelScope.launch {
            recentItemsRepository.observeRecent().collect { items -> state.update { it.copy(recentItems = items) } }
        }
        viewModelScope.launch {
            aggregator.searchableProviders().collect { providers -> state.update { it.copy(searchableProviders = providers) } }
        }
        viewModelScope.launch {
            settingsRepository.preferences.collect { prefs -> state.update { it.withPreferences(prefs) } }
        }
    }

    private fun showInField(text: String) {
        if (field.text.toString() != text) field.setTextAndPlaceCursorAtEnd(text)
    }

    fun onQueryChange(query: String) {
        if (query == state.value.query) return
        tasks.cancelAll()
        if (query.isBlank()) {
            state.update { it.typing(query).reset() }
            showInField("")
            return
        }
        state.update { it.typing(query) }
        showInField(query)
        requestSuggestions(query)
    }

    private fun requestSuggestions(query: String) {
        val current = state.value
        val trimmed = query.trim()
        if (trimmed.length < MIN_SUGGESTION_QUERY_LENGTH) {
            state.update { it.copy(suggestions = null) }
            return
        }
        tasks.run(SLOT_PEOPLE) {
            delay(SUGGESTIONS_DEBOUNCE_MS)
            people.warmUp(trimmed)
        }
        if (!current.settings.suggestionsEnabled) {
            state.update { it.copy(suggestions = SearchSuggestions(query, buildSuggestionTexts(query, it.history, emptyList()))) }
            return
        }
        val providerIds = current.filters.providerIds
        preview?.takeIf { it.complete && it.matches(trimmed, providerIds) }?.let {
            publishSuggestions(query, it)
            return
        }
        tasks.run(SLOT_SUGGEST) {
            delay(SUGGESTIONS_DEBOUNCE_MS)
            val fresh = SuggestionPreview(trimmed, providerIds)
            preview = fresh
            state.update { it.copy(suggesting = true) }
            aggregator.searchAll(SearchQuery(trimmed), providerIds).collect { result ->
                fresh.results += result
                publishSuggestions(query, fresh)
            }
            fresh.complete = true
            state.update { if (it.query == query) it.copy(suggesting = false) else it }
        }
    }

    private fun publishSuggestions(query: String, source: SuggestionPreview) {
        val items = roundRobin(source.results.mapNotNull { it.result.getOrNull()?.items })
        state.update { current ->
            if (current.query != query || current.run != null) return@update current
            current.copy(
                suggestions = SearchSuggestions(
                    query = query,
                    texts = buildSuggestionTexts(query, current.history, items),
                    items = items.filter { current.filters.type == null || it.type == current.filters.type }
                        .take(MAX_SUGGESTION_ITEMS),
                ),
            )
        }
    }

    fun insertQuery(text: String) = onQueryChange(text)

    fun submit(query: String = state.value.query) = submitFrom(query, SubmitOrigin.FIELD)

    fun searchAgain(query: String) = submitFrom(query, SubmitOrigin.HISTORY)

    fun searchInitial(query: String) {
        if (externalQueryHandled || query.isBlank()) return
        externalQueryHandled = true
        submitFrom(query, SubmitOrigin.EXTERNAL)
    }

    private fun submitFrom(query: String, origin: SubmitOrigin) {
        val text = query.trim()
        if (text.isEmpty()) return
        viewModelScope.launch { searchHistoryRepository.record(text) }
        launchSearch(text, origin)
    }

    fun retry() {
        val current = state.value
        val run = current.run
        if (current.query.isNotBlank()) launchSearch(current.query, run?.origin ?: SubmitOrigin.FIELD, reusePreview = false)
    }

    private fun launchSearch(text: String, origin: SubmitOrigin, reusePreview: Boolean = true) {
        tasks.cancelAll()
        val current = state.value
        val providerIds = current.filters.providerIds
        val filtersByProvider = current.filters.providerFilters

        val reusable = preview?.takeIf { reusePreview && filtersByProvider.isEmpty() && it.matches(text, providerIds) }
            ?.results.orEmpty()
        val waitingFor = current.searchableProviders
            .filter { providerIds.isEmpty() || it.id in providerIds }
            .map { ProviderResults(it.id, it.name) }
        val start = reusable.fold(waitingFor) { list, result -> list.withFirstPage(result) }
        val pending = start.filter { it.status == ProviderStatus.Loading }.map { it.providerId }.toSet()
        val toAsk = if (waitingFor.isEmpty()) providerIds else pending
        val mustFetch = waitingFor.isEmpty() || pending.isNotEmpty()

        val launched = current.launching(text, origin, start, fetching = mustFetch)
        state.value = launched.copy(peopleLoading = true, peopleAwaited = true)
        showInField(text)
        val serial = launched.lastSerial
        searchPeople(text, serial)
        if (!mustFetch) return

        tasks.run(SLOT_SEARCH) {
            aggregator.searchAll(SearchQuery(text), toAsk, filtersByProvider).collect { result ->
                state.update { if (it.owns(serial)) it.copy(providers = it.providers.withFirstPage(result)) else it }
            }
            state.update { s ->
                if (!s.owns(serial)) s
                else s.copy(
                    run = s.run?.copy(fetching = false),
                    providers = s.providers.filterNot { it.status == ProviderStatus.Loading },
                )
            }
        }
    }

    private fun searchPeople(text: String, serial: Long) = tasks.run(SLOT_PEOPLE) {
        val headStart = launch {
            delay(PEOPLE_HEAD_START_MS)
            state.update { if (it.owns(serial)) it.copy(peopleAwaited = false) else it }
        }
        val found = people.search(text)
        headStart.cancel()
        state.update { if (it.owns(serial)) it.withPeople(found) else it }
    }

    fun retryProvider(providerId: String) {
        val current = state.value
        val serial = current.run?.serial ?: return
        val text = current.query
        val name = current.providers.firstOrNull { it.providerId == providerId }?.providerName.orEmpty()
        state.update { it.copy(providers = it.providers.updateProvider(providerId) { p -> p.copy(status = ProviderStatus.Loading) }) }
        tasks.run(pagingSlot(providerId)) {
            val result = attempt { aggregator.searchProvider(providerId, current.queryFor(providerId, text, page = 1)) }
            state.update { s ->
                if (s.owns(serial)) s.copy(providers = s.providers.withFirstPage(ProviderSearchResult(providerId, name, result))) else s
            }
        }
    }

    fun loadMore(providerId: String) {
        val current = state.value
        val serial = current.run?.serial ?: return
        val provider = current.providers.firstOrNull { it.providerId == providerId } ?: return
        if (!provider.canLoadMore || tasks.isRunning(pagingSlot(providerId))) return
        val text = current.query
        val page = provider.pages.size + 1
        state.update { it.copy(providers = it.providers.updateProvider(providerId) { p -> p.copy(fetchingNextPage = true) }) }
        tasks.run(pagingSlot(providerId)) {
            val result = attempt { aggregator.searchProvider(providerId, current.queryFor(providerId, text, page = page)) }
            state.update { s ->
                if (!s.owns(serial)) return@update s
                s.copy(
                    providers = s.providers.updateProvider(providerId) { p ->
                        when {
                            p.pages.size + 1 != page -> p.copy(fetchingNextPage = false)
                            else -> result.fold(
                                onSuccess = { next -> p.withPage(next) },
                                onFailure = { p.copy(fetchingNextPage = false, nextPageError = true) },
                            )
                        }
                    },
                )
            }
        }
    }

    fun loadMoreAll() {
        state.value.providers.filter { it.canLoadMore }.forEach { loadMore(it.providerId) }
    }

    fun retryLoadMore(providerId: String? = null) {
        state.update { s ->
            s.copy(
                providers = s.providers.map {
                    if (providerId == null || it.providerId == providerId) it.copy(nextPageError = false) else it
                },
            )
        }
        if (providerId == null) loadMoreAll() else loadMore(providerId)
    }

    fun selectType(type: MediaType?) {
        state.update { it.copy(filters = it.filters.copy(type = type)) }
        settingsRepository.setSearchType(type?.name)
    }

    fun openFilters() = state.update { it.copy(filterDraft = it.filters) }

    fun toggleDraftProvider(providerId: String) = state.update { s ->
        val draft = s.filterDraft ?: return@update s
        val allIds = s.searchableProviders.map { it.id }
        s.copy(filterDraft = draft.copy(providerIds = toggleProviderSelection(draft.providerIds, providerId, allIds)))
    }

    fun updateDraft(draft: SearchFilters) = state.update { if (it.filterDraft == null) it else it.copy(filterDraft = draft) }

    fun closeFilters() {
        val before = state.value
        val draft = before.filterDraft ?: return
        val affectsResults = draft.providerIds != before.filters.providerIds ||
            draft.providerFilters != before.filters.providerFilters
        state.update { it.copy(filters = draft, filterDraft = null) }
        if (draft != before.filters) {
            settingsRepository.setSearchFilters(draft.providerIds, draft.type?.name)
            settingsRepository.setSearchResultsView(draft.view)
        }
        if (!affectsResults) return
        val run = before.run
        when {
            run != null -> launchSearch(before.query, run.origin, reusePreview = false)
            before.query.isNotBlank() -> requestSuggestions(before.query)
        }
    }

    fun openSeeAll(providerId: String) = state.update { it.copy(seeAllProviderId = providerId) }

    fun closeSeeAll() = state.update { it.copy(seeAllProviderId = null) }

    fun onItemOpened(item: MediaItem) {
        viewModelScope.launch { recentItemsRepository.record(item) }
    }

    fun removeHistory(query: String) {
        viewModelScope.launch { searchHistoryRepository.remove(query) }
    }

    fun removeRecentItem(item: MediaItem) {
        viewModelScope.launch { recentItemsRepository.remove(item) }
    }

    fun requestClear(target: ClearTarget) = state.update { it.copy(pendingClear = target) }

    fun dismissClear() = state.update { it.copy(pendingClear = null) }

    fun confirmClear() {
        val target = state.value.pendingClear ?: return
        state.update { it.copy(pendingClear = null) }
        viewModelScope.launch {
            when (target) {
                ClearTarget.HISTORY -> searchHistoryRepository.clear()
                ClearTarget.RECENT_ITEMS -> recentItemsRepository.clear()
            }
        }
    }

    fun onBack(): Boolean {
        val current = state.value
        when {
            current.filterDraft != null -> closeFilters()
            current.seeAllProviderId != null -> closeSeeAll()
            else -> {
                val previous = current.stepBack() ?: return false
                tasks.cancelAll()
                state.value = previous
                showInField(previous.query)
                if (previous.stage == SearchStage.TYPING) requestSuggestions(previous.query)
            }
        }
        return true
    }

    private fun SearchUiState.withPreferences(prefs: AppPreferences): SearchUiState {
        val saved = SearchFilters(
            providerIds = prefs.searchProviderIds,
            type = prefs.searchType?.let { name -> MediaType.entries.firstOrNull { it.name == name } },
            view = prefs.searchResultsView,
        )
        return copy(
            filters = if (filterDraft == null) saved else filters,
            settings = SearchSettings(
                suggestionsEnabled = prefs.searchSuggestions,
                showRecentItems = prefs.searchShowRecentItems,
                contentLayout = prefs.contentLayout,
            ),
        )
    }
}

private class SuggestionPreview(val text: String, val providerIds: Set<String>) {
    val results = mutableListOf<ProviderSearchResult>()
    var complete = false

    fun matches(text: String, providerIds: Set<String>) = this.text == text && this.providerIds == providerIds
}

private class TaskSlots(private val scope: CoroutineScope) {
    private val running = mutableMapOf<String, Job>()

    fun run(slot: String, block: suspend CoroutineScope.() -> Unit) {
        running.remove(slot)?.cancel()
        running[slot] = scope.launch(block = block)
    }

    fun isRunning(slot: String): Boolean = running[slot]?.isActive == true

    fun cancelAll() {
        running.values.forEach { it.cancel() }
        running.clear()
    }
}

private fun SearchUiState.queryFor(providerId: String, text: String, page: Int) =
    SearchQuery(text, page, filters.providerFilters[providerId].orEmpty())

private suspend fun <T> attempt(block: suspend () -> T): Result<T> {
    val outcome = runCatching { block() }
    outcome.exceptionOrNull()?.let { if (it is kotlinx.coroutines.CancellationException) throw it }
    return outcome
}
