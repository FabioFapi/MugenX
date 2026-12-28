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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.rix.mugenx.core.common.currentLocaleTag
import com.rix.mugenx.core.data.ExternalScheduleRepository
import com.rix.mugenx.core.data.FollowedReleases
import com.rix.mugenx.core.data.open.AppOpen
import com.rix.mugenx.core.data.open.AppOpenRequests
import com.rix.mugenx.core.data.HomeLayout
import com.rix.mugenx.core.data.HomeLayoutRepository
import com.rix.mugenx.core.data.HomeLayoutRow
import com.rix.mugenx.core.data.OwnRow
import kotlinx.coroutines.flow.collectLatest
import com.rix.mugenx.core.data.TitleUpdate
import com.rix.mugenx.core.data.TitleUpdatesRepository
import com.rix.mugenx.core.model.HomeSectionDef
import com.rix.mugenx.core.model.MediaType
import com.rix.mugenx.core.model.ScheduledRelease
import com.rix.mugenx.core.providerapi.ProviderCapability
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.take
import kotlinx.datetime.TimeZone

/**
 * Home state: the sections of the selected Home source, the featured title and the user's own rows:
 * continue watching, new episodes, what comes out today among the followed titles, plan to watch,
 * all in the order chosen in the Home layout ([HomeLayoutRepository]).
 *
 * Only the selected source is asked for its sections: the first ones at once, the others as the
 * user gets near them ([loadMoreSections]); if the first ones are all empty the rest is loaded
 * right away. What was loaded is kept per source, so going back to one shows it at once. The
 * featured title comes from the first sections only, so it does not change while scrolling. A
 * change of the layout keeps what is loaded and only asks for the sections that are missing; an own
 * row waits for the sections above it, so nothing is pushed down when they arrive.
 *
 * The sections are loaded again when the day changes (sections such as "today's episodes" depend
 * on it): at midnight while the app is open, and when the Home comes back on screen on a later day
 * ([reloadIfDayChanged]). Today's releases wait for the first sections, and cost a page of the
 * source per title: few titles, and never twice for the same ones on the same day.
 */

data class HomeData(
    val featured: MediaItem?,
    val rows: List<HomeRow>,
    val featuredPending: Boolean = false,
    val sourceId: String? = null,
    val sectionsAsked: Int = 0,
    val hasMoreSections: Boolean = false,
    val featuredCandidates: List<MediaItem> = emptyList(),
) {
    val sections: List<HomeSection> get() = rows.filterIsInstance<HomeRow.Section>().map { it.section }
}

sealed interface HomeRow {
    data class Own(val row: OwnRow) : HomeRow

    data class Section(val section: HomeSection) : HomeRow
}

class HomeViewModel(
    private val aggregator: ProviderAggregator,
    private val providerRegistry: ProviderRegistry,
    private val playbackProgressRepository: PlaybackProgressRepository,
    private val libraryRepository: LibraryRepository,
    private val selectedSource: SelectedSourceRepository,
    private val metadataRepository: TitleMetadataRepository,
    titleUpdates: TitleUpdatesRepository,
    externalSchedule: ExternalScheduleRepository,
    private val layouts: HomeLayoutRepository,
    private val openRequests: AppOpenRequests,
) : ViewModel() {

    private val _rawState = MutableStateFlow<LoadState<SourceHome>>(LoadState.Loading)

    private val shownDay = MutableStateFlow<LocalDate?>(null)

    private val loadedSources = mutableMapOf<String, SourceHome>()
    private var shownSource: String? = null
    private var layout: HomeLayout? = null

    val availableHomeProviders: StateFlow<List<ProviderMetadata>> = selectedSource.sources
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val selectedHomeProviderId: StateFlow<String?> = selectedSource.selectedSourceId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val providerState = _rawState.map { state ->
        when (state) {
            LoadState.Loading -> LoadState.Loading
            is LoadState.Error -> state
            is LoadState.Success -> LoadState.Success(state.data.toHomeData())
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
                data.featuredCandidates.distinctBy { it.sourceProviderId to it.id }.take(WIDE_FEATURED_CANDIDATES)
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

    val newEpisodes: StateFlow<List<TitleUpdate>> = titleUpdates.observeUpdates()
        .map { updates -> updates.sortedByDescending { it.foundAtEpochMillis }.take(MAX_OWN_TITLES) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val planToWatch: StateFlow<List<MediaItem>> = combine(libraryRepository.observeWatchlist(), continueWatching) { saved, watching ->
        val started = watching.mapNotNullTo(mutableSetOf()) { entry -> entry.series?.let { it.sourceProviderId to it.id } }
        saved.filter { it.status == LibraryStatus.PLAN_TO_WATCH && (it.item.sourceProviderId to it.item.id) !in started }
            .sortedByDescending { it.addedAtEpochMillis }
            .map { it.item }
            .take(MAX_OWN_TITLES)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val followed = combine(libraryRepository.observeWatchlist(), playbackProgressRepository.observeContinueWatching()) { saved, watching ->
        (watching.mapNotNull { it.series } + saved.filter { it.status == LibraryStatus.WATCHING }.map { it.item })
            .filter { it.type != MediaType.MOVIE }
            .distinctBy { it.sourceProviderId to it.id }
            .take(MAX_OWN_TITLES)
    }.distinctUntilChangedBy { titles -> titles.map { it.sourceProviderId to it.id }.toSet() }

    private val followedReleases = FollowedReleases(aggregator, externalSchedule)
    private val releasesWorker = Dispatchers.Default.limitedParallelism(1)
    private var releasesDay: LocalDate? = null
    private var releasesTitles: Set<Pair<String, String>> = emptySet()
    private var releases: List<ScheduledRelease> = emptyList()

    @OptIn(ExperimentalCoroutinesApi::class)
    val airingToday: StateFlow<List<ScheduledRelease>> = combine(
        followed,
        shownDay.filterNotNull(),
        _rawState.map { it !is LoadState.Loading }.filter { it }.take(1),
        layouts.hiddenOwnRows,
    ) { titles, day, _, hidden -> (if (OwnRow.AIRING_TODAY in hidden) emptyList() else titles) to day }
        .distinctUntilChanged()
        .flatMapLatest { (titles, day) ->
            flow {
                val keys = titles.map { it.sourceProviderId to it.id }.toSet()
                if (day != releasesDay) releases = emptyList()
                emit(releases)
                if (day == releasesDay && keys == releasesTitles) return@flow
                val found = runCatching { followedReleases.on(day, titles, TimeZone.currentSystemDefault(), currentLocaleTag()) }
                    .onFailure { if (it is CancellationException) throw it }
                    .getOrDefault(emptyList())
                releasesDay = day
                releasesTitles = keys
                releases = found
                emit(found)
            }
        }
        .flowOn(releasesWorker)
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
            combine(
                providerRegistry.installedLoaded,
                providerRegistry.enabledProvidersFlow(),
                selectedSource.selectedSourceId,
            ) { ready, providers, selected ->
                val available = providers.map { it.metadata }.filter { ProviderCapability.HOME_SECTIONS in it.capabilities }.map { it.id }
                SourceChoice(selected).takeIf { ready && (selected in available || (selected == null && available.isEmpty())) }
            }
                .filterNotNull()
                .distinctUntilChanged()
                .collectLatest { choice ->
                    shownSource = choice.providerId
                    if (choice.providerId == null) load() else layouts.observe(choice.providerId).collect(::show)
                }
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
        val day = shownDay.value ?: return
        if (day == today()) return
        load(keepContent = _rawState.value is LoadState.Success)
    }

    private var loadJob: Job? = null
    private var moreWanted = false

    private fun show(chosen: HomeLayout) {
        layout = chosen
        val providerId = shownSource ?: return
        val known = loadedSources[providerId]
        if (known == null || known.failed || shownDay.value != today()) {
            load()
            return
        }
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val arranged = known.copy(rows = layouts.rows(providerId, chosen, known.defs))
            publish(arranged)
            publish(fill(arranged, FIRST_SECTIONS, ::publish))
            if (moreWanted) loadMore(providerId)
        }
    }

    private fun publish(home: SourceHome) {
        loadedSources[home.providerId] = home
        _rawState.value = when {
            home.sources.isEmpty() && home.defs.isNotEmpty() -> LoadState.Success(home)
            home.asked > 0 && home.isEmpty && home.hasMore -> LoadState.Loading
            home.asked == 0 && home.hasMore -> LoadState.Loading
            home.isEmpty -> LoadState.Error(UiText.Res(Res.string.home_empty))
            else -> LoadState.Success(home)
        }
    }

    private fun load(keepContent: Boolean) {
        val providerId = shownSource
        val known = loadedSources[providerId]
        val previousDay = shownDay.value
        shownDay.value = today()
        loadJob?.cancel()
        moreWanted = false
        if (previousDay != shownDay.value) loadedSources.keys.retainAll { it == providerId }
        if (!keepContent) {
            loadedSources.remove(providerId)
            _rawState.value = LoadState.Loading
        }
        if (providerId == null) {
            _rawState.value = LoadState.Error(UiText.Res(Res.string.home_empty))
            return
        }
        val chosen = layout ?: return
        loadJob = viewModelScope.launch {
            val outcome = runCatching {
                val defs = aggregator.homeSectionDefs(providerId)
                val home = SourceHome(providerId, defs, layouts.rows(providerId, chosen, defs))
                val wanted = if (keepContent) maxOf(FIRST_SECTIONS, known?.asked ?: 0) else FIRST_SECTIONS
                fill(home, wanted) { if (!keepContent) publish(it) }
            }.onFailure { if (it is CancellationException) throw it }
            val home = outcome.getOrNull()
            when {
                home == null && !keepContent -> _rawState.value = LoadState.Error(UiText.from(outcome.exceptionOrNull()!!, Res.string.error_network))
                keepContent && (home == null || (home.isEmpty && known?.isEmpty == false)) -> shownDay.value = previousDay
                else -> publish(home!!)
            }
            if (moreWanted) loadMore(providerId)
        }
    }

    private suspend fun fill(start: SourceHome, wanted: Int, onProgress: (SourceHome) -> Unit): SourceHome {
        var home = start
        while (home.hasMore && (home.asked < wanted || home.isEmpty)) {
            val left = home.sources.drop(home.asked)
            val group = (if (home.asked < wanted) left.take(wanted - home.asked) else left).filter { it.id !in home.results }
            val before = home.results
            aggregator.homeSections(home.providerId, group).collect { found ->
                val last = group.indexOfFirst { it.id == found.lastOrNull()?.id }
                home = home.copy(results = before + group.take(last + 1).associate { def -> def.id to found.firstOrNull { it.id == def.id } })
                if (found.isNotEmpty()) onProgress(home)
            }
            home = home.copy(results = group.associate { it.id to null } + home.results)
        }
        return home
    }

    fun loadMoreSections() {
        val providerId = shownSource ?: return
        if (loadJob?.isActive == true) {
            moreWanted = true
            return
        }
        loadJob = viewModelScope.launch { loadMore(providerId) }
    }

    private suspend fun loadMore(providerId: String) {
        moreWanted = false
        val known = loadedSources[providerId]?.takeIf { it.hasMore } ?: return
        publish(fill(known, known.asked + MORE_SECTIONS, ::publish))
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

    val openRequest: StateFlow<AppOpen?> = openRequests.pending

    fun findEntry(request: AppOpen.Resume, onFound: (ContinueWatchingEntry) -> Unit) {
        viewModelScope.launch {
            aggregator.awaitInstalled()
            val entry = playbackProgressRepository.observeContinueWatching().first().firstOrNull { it.key == request.entryKey }
            openRequests.consume(request)
            entry?.let(onFound)
        }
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

private data class SourceHome(
    val providerId: String,
    val defs: List<HomeSectionDef>,
    val rows: List<HomeLayoutRow>,
    val results: Map<String, HomeSection?> = emptyMap(),
) {
    val sources: List<HomeSectionDef> = rows.filterIsInstance<HomeLayoutRow.Section>().filter { it.enabled }.mapNotNull { it.def }.distinctBy { it.id }
    val asked: Int = sources.takeWhile { it.id in results }.size
    val hasMore: Boolean get() = asked < sources.size
    val isEmpty: Boolean get() = sources.take(asked).all { results[it.id] == null }

    val failed: Boolean get() = isEmpty && !hasMore && (defs.isEmpty() || sources.isNotEmpty())

    fun toHomeData(): HomeData {
        val shown = buildList {
            val left = ArrayDeque(sources.take(asked))
            for (row in rows) {
                when {
                    !row.enabled -> Unit
                    row is HomeLayoutRow.Own -> add(HomeRow.Own(row.row))
                    row is HomeLayoutRow.Section && row.def != null -> {
                        val def = left.removeFirstOrNull() ?: if (hasMore) break else continue
                        results[def.id]?.let { add(HomeRow.Section(it.copy(title = row.title))) }
                    }
                }
            }
        }
        val first = sources.take(minOf(asked, FIRST_SECTIONS)).flatMap { results[it.id]?.items.orEmpty() }
        return HomeData(
            featured = first.firstOrNull { it.backdropUrl != null } ?: first.firstOrNull(),
            rows = shown,
            sourceId = providerId,
            sectionsAsked = asked,
            hasMoreSections = hasMore,
            featuredCandidates = first,
        )
    }
}

private data class SourceChoice(val providerId: String?)

private const val MIDNIGHT_MARGIN_MS = 5_000L

private const val WIDE_FEATURED_CANDIDATES = 12
private const val FIRST_SECTIONS = 4
private const val MORE_SECTIONS = 2
private const val MAX_OWN_TITLES = 20
private const val FEATURED_ART_WAIT_MS = 4_000L
