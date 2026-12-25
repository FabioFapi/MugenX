package com.rix.mugenx.feature.calendar

import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.common.firstDayOfWeekIso
import com.rix.mugenx.core.common.today
import com.rix.mugenx.core.common.currentLocaleTag
import com.rix.mugenx.core.data.DerivedCalendar
import com.rix.mugenx.core.data.ExternalScheduleRepository
import com.rix.mugenx.core.data.LibraryRepository
import com.rix.mugenx.core.data.PlaybackProgressRepository
import com.rix.mugenx.core.data.ProviderAggregator
import com.rix.mugenx.core.data.ProviderRegistry
import com.rix.mugenx.core.data.ReleaseReminderRepository
import com.rix.mugenx.core.data.ReminderKey
import com.rix.mugenx.core.data.TitleUpdatesRepository
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.ScheduledRelease
import com.rix.mugenx.core.network.SettingsRepository
import com.rix.mugenx.core.providerapi.ProviderCapability
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.UiText
import com.rix.mugenx.core.ui.component.SourceOption
import com.rix.mugenx.core.ui.state.LoadState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/**
 * Calendar state: the shown week (starting on the locale's first day of the week) and the
 * releases of the selected source for it.
 *
 * The source is the one picked in Home (the same setting, so switching it here switches Home and
 * the other way round). When the source publishes a calendar, its releases are shown; when it
 * publishes none, its calendar fails or is empty for the week, the week is built from the series
 * the user follows on that source and from its catalog, with dates from the plugin, AniList or
 * TMDB ([DerivedCalendar]), so the Calendar works with every source.
 * Calendars already downloaded are kept in memory per source and week. A week that is still loading
 * after [NO_RESULTS_AFTER_MS] says that nothing was found and offers to try again; the search goes on
 * and what it finds later takes the place of the message.
 *
 * Also the titles the user follows (highlighted, or the only ones shown with [onlyMine]) and the
 * release reminders.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModel(
    private val aggregator: ProviderAggregator,
    registry: ProviderRegistry,
    private val settings: SettingsRepository,
    library: LibraryRepository,
    progress: PlaybackProgressRepository,
    titleUpdates: TitleUpdatesRepository,
    private val reminders: ReleaseReminderRepository,
    externalSchedule: ExternalScheduleRepository,
) : ViewModel() {

    val sources: StateFlow<List<SourceOption>?> = registry.enabledProvidersFlow()
        .map { providers ->
            providers.map { it.metadata }
                .filter { ProviderCapability.HOME_SECTIONS in it.capabilities }
                .map { SourceOption(it.id, it.displayName) }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val selectedSource: StateFlow<SourceOption?> = combine(settings.preferences, sources) { preferences, available ->
        available.orEmpty().let { list -> list.firstOrNull { it.id == preferences.homeProviderFilter } ?: list.firstOrNull() }
    }.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun selectSource(id: String) = settings.setHomeProviderFilter(id)

    val reminderKeys: StateFlow<Set<ReminderKey>> = reminders.observeKeys()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    private val libraryItems = library.observeWatchlist().map { list -> list.map { it.item } }
    private val watchingItems = progress.observeContinueWatching().map { list -> list.map { it.series ?: it.item } }

    val followed: StateFlow<FollowedTitles> = combine(libraryItems, watchingItems, reminderKeys) { saved, watching, reminderSet ->
        val keys = mutableSetOf<String>()
        val titles = mutableSetOf<String>()
        (saved + watching).forEach { item ->
            keys += FollowedTitles.key(item.sourceProviderId, item.id)
            titles += normalizeTitle(item.title)
        }
        reminderSet.forEach { keys += FollowedTitles.key(it.providerId, it.itemId) }
        FollowedTitles(keys, titles - "")
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, FollowedTitles())

    private val _onlyMine = MutableStateFlow(false)

    val onlyMine: StateFlow<Boolean> = _onlyMine.asStateFlow()

    fun setOnlyMine(value: Boolean) {
        _onlyMine.value = value
    }

    fun toggleReminder(entry: CalendarEntry) {
        viewModelScope.launch { reminders.toggle(entry.providerId, entry.release) }
    }

    private val firstDayOfWeek = DayOfWeek(firstDayOfWeekIso())

    private val currentWeekStart: LocalDate get() = weekStartOf(today(), firstDayOfWeek)

    private val _weekStart = MutableStateFlow(currentWeekStart)
    val weekStart: StateFlow<LocalDate> = _weekStart.asStateFlow()

    private val _schedule = MutableStateFlow<LoadState<CalendarWeek>>(LoadState.Loading)
    val schedule: StateFlow<LoadState<CalendarWeek>> = _schedule.asStateFlow()

    fun previousWeek() {
        _weekStart.value = _weekStart.value.minus(1, DateTimeUnit.WEEK)
    }

    fun nextWeek() {
        _weekStart.value = _weekStart.value.plus(1, DateTimeUnit.WEEK)
    }

    fun thisWeek() {
        _weekStart.value = currentWeekStart
    }

    fun retry() {
        ownCalendars.clear()
        reloadTick.value++
    }

    private val ownCalendars = mutableMapOf<Pair<String, LocalDate>, Result<List<ScheduledRelease>>?>()
    private val reloadTick = MutableStateFlow(0)
    private val derivedCalendar = DerivedCalendar(aggregator, externalSchedule)

    private val worker = Dispatchers.Default.limitedParallelism(1)

    private val followedItems = combine(libraryItems, watchingItems) { saved, watching -> saved + watching }
        .distinctUntilChanged { old, new -> old.toSet() == new.toSet() }

    init {
        viewModelScope.launch {
            val requests = combine(
                _weekStart,
                selectedSource,
                followedItems,
                titleUpdates.observeUpdates(),
                reloadTick,
            ) { start, source, followedList, updates, reload -> LoadRequest(start, source, followedList.toSet(), updates, reload) }
            _schedule.subscriptionCount.map { it > 0 }.distinctUntilChanged()
                .flatMapLatest { shown -> if (shown) requests else flowOf(null) }
                .collectLatest { request -> if (request != null && request != completed) loadOrWarn(request) }
        }
    }

    private data class LoadRequest(
        val start: LocalDate,
        val source: SourceOption?,
        val followed: Set<MediaItem>,
        val updates: List<com.rix.mugenx.core.data.TitleUpdate>,
        val reload: Int,
    )

    private var completed: LoadRequest? = null

    private var shownInFull: Pair<String, LocalDate>? = null

    private var lastReload = 0

    private suspend fun loadOrWarn(request: LoadRequest) = coroutineScope {
        launch { _schedule.warnIfStillLoading(NO_RESULTS_AFTER_MS) }
        load(request)
    }

    private suspend fun load(request: LoadRequest) {
        val source = request.source ?: run {
            _schedule.value = LoadState.Loading
            return
        }
        completed = null
        val start = request.start
        val zone = TimeZone.currentSystemDefault()
        val (from, to) = weekWindow(start, zone)
        val cacheKey = source.id to start
        if (!ownCalendars.containsKey(cacheKey) || _schedule.value !is LoadState.Success) _schedule.value = LoadState.Loading
        try {
            val own = if (ownCalendars.containsKey(cacheKey)) {
                ownCalendars[cacheKey]
            } else {
                aggregator.releaseCalendarOf(source.id, from, to).also {
                    currentCoroutineContext().ensureActive()
                    ownCalendars[cacheKey] = it
                }
            }
            val ownReleases = own?.getOrNull().orEmpty()
            val failed = own?.isFailure == true
            val derived = if (ownReleases.isEmpty()) {
                val retryFailed = request.reload != lastReload
                lastReload = request.reload
                derivedCalendar.build(
                    providerId = source.id,
                    followedTitles = request.followed.filter { it.sourceProviderId == source.id },
                    updates = request.updates.filter { it.item.sourceProviderId == source.id },
                    fromEpochMillis = from,
                    toEpochMillis = to,
                    zone = zone,
                    language = currentLocaleTag(),
                    retryFailed = retryFailed,
                )
            } else {
                flowOf(emptyList())
            }
            val steps = if (shownInFull == cacheKey && _schedule.value is LoadState.Success) flow { emit(derived.last()) } else derived
            steps.map { found ->
                buildWeek(
                    start = start,
                    entries = (ownReleases + found).map { CalendarEntry(source.id, source.displayName, it) },
                    zone = zone,
                    failedProviders = if (failed) listOf(source.displayName) else emptyList(),
                    derivedFrom = if (ownReleases.isEmpty()) source.displayName else null,
                )
            }.flowOn(worker).collect { week -> _schedule.value = LoadState.Success(week) }
            completed = request
            shownInFull = cacheKey
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _schedule.value = LoadState.Error(UiText.from(e, Res.string.error_network))
        }
    }
}

internal const val NO_RESULTS_AFTER_MS = 25_000L

internal suspend fun <T> MutableStateFlow<LoadState<T>>.warnIfStillLoading(afterMillis: Long) {
    delay(afterMillis)
    compareAndSet(LoadState.Loading, LoadState.Error(UiText.Res(Res.string.calendar_slow_hint)))
}
