package com.rix.mugenx.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.common.currentTimeMillis
import com.rix.mugenx.core.common.startOfDayEpochMillis
import com.rix.mugenx.core.common.today
import com.rix.mugenx.core.data.ContinueWatchingEntry
import com.rix.mugenx.core.data.LibraryRepository
import com.rix.mugenx.core.data.LibraryStatus
import com.rix.mugenx.core.data.PlaybackProgressRepository
import com.rix.mugenx.core.data.ProviderAggregator
import com.rix.mugenx.core.data.ProviderRegistry
import com.rix.mugenx.core.data.SelectedSourceRepository
import com.rix.mugenx.core.data.metadata.TitleMetadataRepository
import com.rix.mugenx.core.common.isDesktop
import com.rix.mugenx.core.model.HomeSection
import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.providerapi.PlaybackSource
import com.rix.mugenx.core.providerapi.ProviderMetadata
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.UiText
import com.rix.mugenx.core.ui.state.LoadState
import com.rix.mugenx.core.ui.state.dataOrNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Home state: sections from the enabled providers filtered by the selected Home source, the
 * featured title and the continue watching entries. The sections are loaded again when the day
 * changes (sections such as "today's episodes" depend on it): at midnight while the app is open,
 * and when the Home comes back on screen on a later day ([reloadIfDayChanged]).
 */

data class HomeData(
    val featured: MediaItem?,
    val sections: List<HomeSection>,
    val featuredPending: Boolean = false,
)


class HomeViewModel(
    private val aggregator: ProviderAggregator,
    private val providerRegistry: ProviderRegistry,
    private val playbackProgressRepository: PlaybackProgressRepository,
    private val libraryRepository: LibraryRepository,
    private val selectedSource: SelectedSourceRepository,
    private val metadataRepository: TitleMetadataRepository,
) : ViewModel() {

    private val _rawState = MutableStateFlow<LoadState<LoadedSections>>(LoadState.Loading)

    private var loadedDay: LocalDate? = null

    val availableHomeProviders: StateFlow<List<ProviderMetadata>> = selectedSource.sources
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val selectedHomeProviderId: StateFlow<String?> = selectedSource.selectedSourceId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val providerState = combine(_rawState, selectedHomeProviderId) { state, providerId ->
        when (state) {
            LoadState.Loading -> return@combine LoadState.Loading
            is LoadState.Error -> return@combine state
            is LoadState.Success -> Unit
        }
        if (providerId == null) return@combine LoadState.Loading
        val filtered = state.data.sections.filter { it.providerId == providerId }
        when {
            filtered.isNotEmpty() -> {
                val items = filtered.flatMap { it.items }
                LoadState.Success(HomeData(featured = items.firstOrNull { it.backdropUrl != null } ?: items.firstOrNull(), sections = filtered))
            }
            !state.data.complete -> LoadState.Loading
            else -> LoadState.Error(UiText.Res(Res.string.home_empty))
        }
    }

    private var bannerCandidates: List<Pair<String, String>> = emptyList()
    private var bannerPick: MediaItem? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<LoadState<HomeData>> = providerState
        .flatMapLatest { state ->
            val data = state.dataOrNull
            if (data == null || !metadataRepository.enabled) return@flatMapLatest flowOf(state)
            val candidates = if (isDesktop) {
                data.sections.flatMap { it.items }.distinctBy { it.sourceProviderId to it.id }.take(WIDE_FEATURED_CANDIDATES)
            } else {
                listOfNotNull(data.featured)
            }
            val key = candidates.map { it.sourceProviderId to it.id }
            if (key == bannerCandidates) return@flatMapLatest flowOf(LoadState.Success(data.copy(featured = bannerPick ?: data.featured)))
            flow {
                emit(LoadState.Success(data.copy(featured = null, featuredPending = true)))
                val pick = withTimeoutOrNull(FEATURED_ART_WAIT_MS) {
                    val chosen = if (isDesktop) firstWithBackdrop(candidates) else null
                    (chosen ?: data.featured)?.also { loadArt(it) }
                }
                bannerCandidates = key
                bannerPick = pick
                emit(LoadState.Success(data.copy(featured = pick ?: data.featured)))
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LoadState.Loading)

    private suspend fun loadArt(item: MediaItem) {
        viewModelScope.async { runCatching { metadataRepository.loadCardArt(item) }.onFailure { if (it is CancellationException) throw it } }.await()
    }

    private suspend fun firstWithBackdrop(candidates: List<MediaItem>): MediaItem? {
        val matches = candidates.map { item ->
            viewModelScope.async { runCatching { metadataRepository.match(item) }.onFailure { if (it is CancellationException) throw it }.getOrNull() }
        }
        return candidates.indices.firstNotNullOfOrNull { i -> candidates[i].takeIf { matches[i].await()?.backdropUrl != null } }
    }

    val continueWatching: StateFlow<List<ContinueWatchingEntry>> = playbackProgressRepository.observeContinueWatching()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val featured: StateFlow<MediaItem?> = uiState
        .map { it.dataOrNull?.featured }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val featuredSaved: StateFlow<Boolean> = featured
        .flatMapLatest { item -> item?.let { libraryRepository.observeIsSaved(it) } ?: flowOf(false) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        viewModelScope.launch {
            combine(providerRegistry.installedLoaded, providerRegistry.enabledProvidersFlow()) { ready, providers ->
                providers.map { it.metadata.id }.toSet().takeIf { ready }
            }
                .filterNotNull()
                .distinctUntilChanged()
                .collect { load() }
        }
        viewModelScope.launch {
            while (isActive) {
                val nextMidnight = today().plus(DatePeriod(days = 1)).startOfDayEpochMillis()
                delay((nextMidnight - currentTimeMillis()).coerceAtLeast(0L) + MIDNIGHT_MARGIN_MS)
                reloadIfDayChanged()
            }
        }
    }

    fun load() = load(keepContent = false)

    fun reloadIfDayChanged() {
        val day = loadedDay ?: return
        if (day == today()) return
        load(keepContent = _rawState.value is LoadState.Success)
    }

    private var loadJob: Job? = null

    private fun load(keepContent: Boolean) {
        val previousDay = loadedDay
        loadedDay = today()
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (!keepContent) _rawState.value = LoadState.Loading
            var loaded = emptyList<HomeSection>()
            val outcome = runCatching {
                aggregator.homeSections().collect { sections ->
                    loaded = sections
                    if (!keepContent && sections.isNotEmpty()) _rawState.value = LoadState.Success(LoadedSections(sections, complete = false))
                }
            }.onFailure { if (it is CancellationException) throw it }
            when {
                loaded.isNotEmpty() -> _rawState.value = LoadState.Success(LoadedSections(loaded, complete = true))
                keepContent -> loadedDay = previousDay
                outcome.isFailure -> _rawState.value = LoadState.Error(UiText.from(outcome.exceptionOrNull()!!, Res.string.error_network))
                else -> _rawState.value = LoadState.Error(UiText.Res(Res.string.home_empty))
            }
        }
    }

    fun selectHomeProvider(providerId: String) {
        selectedSource.select(providerId)
    }

    fun removeFromContinueWatching(entry: ContinueWatchingEntry) {
        viewModelScope.launch { playbackProgressRepository.hideFromContinueWatching(entry) }
    }

    fun resolvePlayback(item: MediaItem, onResolved: (List<PlaybackSource>) -> Unit) {
        viewModelScope.launch { onResolved(aggregator.loadLinks(item)) }
    }

    fun resolveContinueWatching(
        entry: ContinueWatchingEntry,
        onResolved: (List<PlaybackSource>, MediaDetails?) -> Unit,
    ) {
        viewModelScope.launch {
            val details = entry.series?.let { series -> async { runCatching { aggregator.loadDetails(series) }.getOrNull() } }
            val sources = aggregator.loadLinks(entry.item)
            onResolved(sources, details?.await())
        }
    }

    fun toggleFeaturedInLibrary() {
        val item = featured.value ?: return
        viewModelScope.launch {
            if (featuredSaved.value) {
                libraryRepository.remove(item)
            } else {
                libraryRepository.setStatus(item, LibraryStatus.PLAN_TO_WATCH)
            }
        }
    }
}

private data class LoadedSections(val sections: List<HomeSection>, val complete: Boolean)

private const val MIDNIGHT_MARGIN_MS = 5_000L

private const val WIDE_FEATURED_CANDIDATES = 12
private const val FEATURED_ART_WAIT_MS = 4_000L
