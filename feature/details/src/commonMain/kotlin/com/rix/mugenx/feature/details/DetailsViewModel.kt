package com.rix.mugenx.feature.details

import com.rix.mugenx.core.model.PersonRole
import com.rix.mugenx.core.model.Person
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import com.rix.mugenx.core.model.SearchQuery
import com.rix.mugenx.core.data.TitleUpdatesRepository
import com.rix.mugenx.core.data.LibraryCategoryRepository
import com.rix.mugenx.core.data.LibraryCategory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.data.LibraryEntry
import com.rix.mugenx.core.data.LibraryRepository
import com.rix.mugenx.core.data.LibraryStatus
import com.rix.mugenx.core.data.PlaybackProgressRepository
import com.rix.mugenx.core.data.WatchProgress
import com.rix.mugenx.core.data.ProviderAggregator
import com.rix.mugenx.core.data.anilist.AniListCharacter
import com.rix.mugenx.core.data.anilist.AniListMedia
import com.rix.mugenx.core.data.anilist.AniListRepository
import com.rix.mugenx.core.data.anilist.AniListStatus
import com.rix.mugenx.core.data.aniskip.AniSkipRepository
import com.rix.mugenx.core.data.kitsu.KitsuMedia
import com.rix.mugenx.core.data.kitsu.KitsuRepository
import com.rix.mugenx.core.data.kitsu.KitsuStatus
import com.rix.mugenx.core.data.simkl.SimklMedia
import com.rix.mugenx.core.data.simkl.SimklRef
import com.rix.mugenx.core.data.simkl.SimklRepository
import com.rix.mugenx.core.data.simkl.SimklStatus
import com.rix.mugenx.core.data.myanimelist.MyAnimeListMedia
import com.rix.mugenx.core.data.myanimelist.MyAnimeListRepository
import com.rix.mugenx.core.data.myanimelist.MyAnimeListStatus
import com.rix.mugenx.core.data.reviews.TitleRatings
import com.rix.mugenx.core.data.reviews.chosen
import com.rix.mugenx.core.network.SettingsRepository
import com.rix.mugenx.core.data.reviews.TitleReviews
import com.rix.mugenx.core.data.reviews.TitleReviewsRepository
import com.rix.mugenx.core.data.metadata.CardArt
import com.rix.mugenx.core.data.metadata.TitleExtras
import com.rix.mugenx.core.data.metadata.TitleMetadataRepository
import com.rix.mugenx.core.data.metadata.TmdbCandidate
import com.rix.mugenx.core.data.metadata.TmdbMatchInfo
import com.rix.mugenx.core.data.tmdb.TmdbMatching
import kotlinx.coroutines.CancellationException
import com.rix.mugenx.core.common.currentLocaleTag
import com.rix.mugenx.core.model.MediaDetails
import com.rix.mugenx.core.model.Episode
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.model.Season
import com.rix.mugenx.core.player.DownloadInfo
import com.rix.mugenx.core.player.DownloadMetadata
import com.rix.mugenx.core.player.DownloadState
import com.rix.mugenx.core.player.DownloadRepository
import com.rix.mugenx.core.providerapi.PlaybackSource
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.UiText
import com.rix.mugenx.core.ui.state.LoadState
import com.rix.mugenx.core.ui.state.dataOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * State of the details screen: title details, AniList characters, the list entries on the
 * linked AniList, MyAnimeList, Kitsu and Simkl accounts, ratings (the platform chosen in the settings first) and reviews,
 * local library status, playback source resolution, downloads and the watched state of episodes.
 */

sealed interface TrackerPanelState<out M> {
    data object Hidden : TrackerPanelState<Nothing>
    data object Loading : TrackerPanelState<Nothing>
    data class Ready<out M>(val media: M, val saving: Boolean = false) : TrackerPanelState<M>
    data class Error(val message: UiText) : TrackerPanelState<Nothing>
}

typealias AniListPanelState = TrackerPanelState<AniListMedia>
typealias MyAnimeListPanelState = TrackerPanelState<MyAnimeListMedia>
typealias KitsuPanelState = TrackerPanelState<KitsuMedia>
typealias SimklPanelState = TrackerPanelState<SimklMedia>

sealed interface ReviewsState {
    data object Hidden : ReviewsState
    data object Loading : ReviewsState
    data class Ready(val ratings: TitleRatings?, val sources: List<TitleReviews> = emptyList()) : ReviewsState {
        val reviews: TitleReviews? get() = sources.firstOrNull()
    }
}

data class MigrationResults(val providerName: String, val items: List<MediaItem>)

data class MigrationState(val searching: Boolean = false, val results: List<MigrationResults> = emptyList())

data class MatchDialogState(
    val query: String,
    val current: TmdbMatchInfo,
    val searching: Boolean = false,
    val results: List<TmdbCandidate> = emptyList(),
)

class DetailsViewModel(
    private val item: MediaItem,
    private val aggregator: ProviderAggregator,
    private val libraryRepository: LibraryRepository,
    private val downloadRepository: DownloadRepository,
    private val aniListRepository: AniListRepository,
    private val playbackProgressRepository: PlaybackProgressRepository,
    private val categoryRepository: LibraryCategoryRepository,
    private val titleUpdates: TitleUpdatesRepository,
    private val reviewsRepository: TitleReviewsRepository,
    private val myAnimeListRepository: MyAnimeListRepository,
    private val kitsuRepository: KitsuRepository,
    private val simklRepository: SimklRepository,
    private val aniSkipRepository: AniSkipRepository,
    private val metadataRepository: TitleMetadataRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    val categories: StateFlow<List<LibraryCategory>> = categoryRepository.observeCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val assignedCategories: StateFlow<Set<Long>> = categoryRepository.observeAssignments()
        .map { it[LibraryCategoryRepository.key(item)].orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun setCategories(ids: Set<Long>) {
        viewModelScope.launch { categoryRepository.setCategories(item, ids) }
    }

    private val _migration = MutableStateFlow<MigrationState?>(null)
    val migration: StateFlow<MigrationState?> = _migration.asStateFlow()
    private var migrationJob: Job? = null

    fun startMigration() {
        migrationJob?.cancel()
        _migration.value = MigrationState(searching = true)
        migrationJob = viewModelScope.launch {
            aggregator.searchAll(SearchQuery(item.title)).collect { result ->
                if (result.providerId == item.sourceProviderId) return@collect
                val items = result.result.getOrNull()?.items.orEmpty().distinctBy { it.id }
                if (items.isNotEmpty()) {
                    _migration.update { it?.copy(results = it.results + MigrationResults(result.providerName, items)) }
                }
            }
            _migration.update { it?.copy(searching = false) }
        }
    }

    fun cancelMigration() {
        migrationJob?.cancel()
        _migration.value = null
    }

    fun migrateTo(target: MediaItem, onDone: (MediaItem) -> Unit) {
        migrationJob?.cancel()
        viewModelScope.launch {
            val status = libraryEntry.value?.status ?: LibraryStatus.PLAN_TO_WATCH
            val categories = assignedCategories.value
            libraryRepository.setStatus(target, status)
            categoryRepository.setCategories(target, categories)
            libraryRepository.remove(item)
            categoryRepository.clear(item)
            _migration.value = null
            onDone(target)
        }
    }

    fun createCategory(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = categoryRepository.create(name)
            categoryRepository.setCategories(item, assignedCategories.value + id)
        }
    }

    private val _aniList = MutableStateFlow<AniListPanelState>(TrackerPanelState.Hidden)
    val aniList: StateFlow<AniListPanelState> = _aniList.asStateFlow()

    private val _myAnimeList = MutableStateFlow<MyAnimeListPanelState>(TrackerPanelState.Hidden)
    val myAnimeList: StateFlow<MyAnimeListPanelState> = _myAnimeList.asStateFlow()

    private val _kitsu = MutableStateFlow<KitsuPanelState>(TrackerPanelState.Hidden)
    val kitsu: StateFlow<KitsuPanelState> = _kitsu.asStateFlow()

    private val _simkl = MutableStateFlow<SimklPanelState>(TrackerPanelState.Hidden)
    val simkl: StateFlow<SimklPanelState> = _simkl.asStateFlow()
    private var simklRef: SimklRef? = null
    private var simklJob: Job? = null

    private val _characters = MutableStateFlow<LoadState<List<AniListCharacter>>>(LoadState.Success(emptyList()))
    val characters: StateFlow<LoadState<List<AniListCharacter>>> = _characters.asStateFlow()

    private val _animeDirectors = MutableStateFlow<List<Person>>(emptyList())
    val animeDirectors: StateFlow<List<Person>> = _animeDirectors.asStateFlow()

    private val _uiState = MutableStateFlow<LoadState<MediaDetails>>(LoadState.Loading)
    val uiState: StateFlow<LoadState<MediaDetails>> = _uiState.asStateFlow()

    private val _reviews = MutableStateFlow<ReviewsState>(ReviewsState.Hidden)
    private var reviewsJob: Job? = null
    val reviews: StateFlow<ReviewsState> = combine(_reviews, settingsRepository.preferences, _uiState) { state, preferences, _ ->
        if (state !is ReviewsState.Ready) return@combine state
        state.copy(ratings = state.ratings?.chosen(typedItem.type, preferences.animeRating))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReviewsState.Hidden)

    private val typedItem: MediaItem
        get() = _uiState.value.dataOrNull?.item?.let { item.copy(type = it.type) } ?: item

    val libraryEntry: StateFlow<LibraryEntry?> = libraryRepository.observeEntry(item)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)


    fun load() {
        viewModelScope.launch {
            _uiState.value = LoadState.Loading
            runCatching { aggregator.loadDetails(item) }
                .onSuccess { loaded ->
                    _uiState.value = LoadState.Success(loaded)
                    val it = reviewsRepository.withAnimeIds(loaded)
                    if (it !== loaded) _uiState.value = LoadState.Success(it)
                    loadAniList(it)
                    loadMyAnimeList(it)
                    loadKitsu(it)
                    simklRef = null
                    loadSimkl(it)
                    loadCharacters(it)
                    loadReviews(it)
                    providerDetails = it
                    loadMetadata(it)
                }
                .onFailure { _uiState.value = LoadState.Error(UiText.from(it, Res.string.error_network)) }
        }
    }

    private var providerDetails: MediaDetails? = null
    private var metadataJob: Job? = null

    val cardArt: StateFlow<CardArt?> = metadataRepository.observeCardArt(item)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _extras = MutableStateFlow<TitleExtras?>(null)
    val extras: StateFlow<TitleExtras?> = _extras.asStateFlow()

    private val _tmdbMatch = MutableStateFlow<TmdbMatchInfo>(TmdbMatchInfo.Disabled)
    val tmdbMatch: StateFlow<TmdbMatchInfo> = _tmdbMatch.asStateFlow()

    private fun loadMetadata(details: MediaDetails) {
        metadataJob?.cancel()
        if (!metadataRepository.enabled) return
        metadataJob = viewModelScope.launch {
            val enriched = try {
                metadataRepository.enrich(details)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@launch
            }
            loadSimkl(enriched.details)
            if (enriched.details.item.type != details.item.type) loadReviews(enriched.details)
            _tmdbMatch.value = enriched.match
            _extras.value = enriched.extras
            if (_uiState.value is LoadState.Success) _uiState.value = LoadState.Success(enriched.details)
        }
    }

    private val _matchDialog = MutableStateFlow<MatchDialogState?>(null)
    val matchDialog: StateFlow<MatchDialogState?> = _matchDialog.asStateFlow()
    private var matchSearchJob: Job? = null

    fun openMatchDialog() {
        val query = TmdbMatching.cleanTitle(item.title)
        _matchDialog.value = MatchDialogState(query = query, current = _tmdbMatch.value)
        searchMatch(query)
    }

    fun closeMatchDialog() {
        matchSearchJob?.cancel()
        _matchDialog.value = null
    }

    fun searchMatch(query: String) {
        _matchDialog.update { it?.copy(query = query, searching = true) }
        matchSearchJob?.cancel()
        matchSearchJob = viewModelScope.launch {
            delay(MATCH_SEARCH_DEBOUNCE_MS)
            val results = runCatching { metadataRepository.searchCandidates(query) }.getOrDefault(emptyList())
            _matchDialog.update { it?.copy(results = results, searching = false) }
        }
    }

    fun chooseMatch(candidate: TmdbCandidate) {
        closeMatchDialog()
        viewModelScope.launch {
            runCatching { metadataRepository.setManualMatch(item, candidate.kind, candidate.id) }.onFailure { return@launch }
            showProviderDetails()
            providerDetails?.let(::loadMetadata)
        }
    }

    fun useSourceData() {
        closeMatchDialog()
        viewModelScope.launch {
            metadataRepository.useSourceData(item)
            metadataJob?.cancel()
            showProviderDetails()
            _tmdbMatch.value = TmdbMatchInfo.Unmatched(manual = true)
        }
    }

    fun automaticMatch() {
        closeMatchDialog()
        viewModelScope.launch {
            metadataRepository.resetMatch(item)
            showProviderDetails()
            providerDetails?.let(::loadMetadata)
        }
    }

    private fun showProviderDetails() {
        _extras.value = null
        providerDetails?.let { if (_uiState.value is LoadState.Success) _uiState.value = LoadState.Success(it) }
    }

    init {
        load()
        viewModelScope.launch { titleUpdates.markSeen(item) }
    }

    fun resolvePlayback(target: MediaItem? = null, onResolved: (MediaItem, List<PlaybackSource>) -> Unit) {
        viewModelScope.launch {
            val item = target ?: typedItem
            onResolved(item, aggregator.loadLinks(item))
        }
    }

    fun setLibraryStatus(status: LibraryStatus) {
        viewModelScope.launch {
            libraryRepository.setStatus(typedItem, status)
        }
    }

    fun removeFromLibrary() {
        viewModelScope.launch {
            libraryRepository.remove(item)
            categoryRepository.clear(item)
        }
    }

    val watchProgress: StateFlow<Map<String, WatchProgress>> = playbackProgressRepository.observeProgress(item.sourceProviderId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun setWatched(episode: Episode, watched: Boolean) {
        viewModelScope.launch {
            if (watched) {
                playbackProgressRepository.markWatched(listOf(episode.item))
            } else {
                playbackProgressRepository.markUnwatched(episode.item)
            }
        }
    }

    fun markPreviousWatched(episode: Episode, season: Season) {
        val index = season.episodes.indexOfFirst { it.item.id == episode.item.id }
        if (index <= 0) return
        val progress = watchProgress.value
        val pending = season.episodes.take(index).map { it.item }.filterNot { progress[it.id]?.isWatched == true }
        viewModelScope.launch { playbackProgressRepository.markWatched(pending) }
    }

    val aniListId: Int?
        get() = uiState.value.dataOrNull?.externalIds?.aniList

    private fun loadAniList(details: MediaDetails) {
        val id = details.externalIds.aniList
        if (id == null || aniListRepository.user.value == null) {
            _aniList.value = TrackerPanelState.Hidden
            return
        }
        viewModelScope.launch {
            _aniList.value = TrackerPanelState.Loading
            _aniList.value = runCatching { aniListRepository.media(id) }.fold(
                onSuccess = { media -> media?.let { TrackerPanelState.Ready(it) } ?: TrackerPanelState.Hidden },
                onFailure = { TrackerPanelState.Error(UiText.from(it, Res.string.anilist_error_unavailable)) },
            )
        }
    }

    private fun loadMyAnimeList(details: MediaDetails) {
        val ids = details.externalIds
        if (!myAnimeListRepository.enabled || myAnimeListRepository.user.value == null || ids.aniList == null && ids.myAnimeList == null) {
            _myAnimeList.value = TrackerPanelState.Hidden
            return
        }
        viewModelScope.launch {
            _myAnimeList.value = TrackerPanelState.Loading
            val malId = aniSkipRepository.resolveMalId(ids.myAnimeList, ids.aniList)
            if (malId == null) {
                _myAnimeList.value = TrackerPanelState.Hidden
                return@launch
            }
            _myAnimeList.value = runCatching { myAnimeListRepository.media(malId) }.fold(
                onSuccess = { TrackerPanelState.Ready(it) },
                onFailure = { TrackerPanelState.Error(UiText.from(it, Res.string.mal_error_unavailable)) },
            )
        }
    }

    private fun loadKitsu(details: MediaDetails) {
        val ids = details.externalIds
        if (kitsuRepository.user.value == null || ids.aniList == null && ids.myAnimeList == null) {
            _kitsu.value = TrackerPanelState.Hidden
            return
        }
        viewModelScope.launch {
            _kitsu.value = TrackerPanelState.Loading
            _kitsu.value = runCatching {
                kitsuRepository.media(aniSkipRepository.resolveMalId(ids.myAnimeList, ids.aniList), ids.aniList)
            }.fold(
                onSuccess = { media -> media?.let { TrackerPanelState.Ready(it) } ?: TrackerPanelState.Hidden },
                onFailure = { TrackerPanelState.Error(UiText.from(it, Res.string.kitsu_error_unavailable)) },
            )
        }
    }

    private fun loadSimkl(details: MediaDetails) {
        val ref = SimklRef.from(details.externalIds, details.item.type)
        if (!simklRepository.enabled || simklRepository.user.value == null || ref == null) {
            simklJob?.cancel()
            simklRef = null
            _simkl.value = TrackerPanelState.Hidden
            return
        }
        if (ref == simklRef) return
        simklRef = ref
        simklJob?.cancel()
        simklJob = viewModelScope.launch {
            _simkl.value = TrackerPanelState.Loading
            _simkl.value = try {
                TrackerPanelState.Ready(simklRepository.media(ref))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                TrackerPanelState.Error(UiText.from(e, Res.string.simkl_error_unavailable))
            }
        }
    }

    private fun loadCharacters(details: MediaDetails) {
        val id = details.externalIds.aniList
        if (id == null) {
            _characters.value = LoadState.Success(emptyList())
            _animeDirectors.value = emptyList()
            return
        }
        viewModelScope.launch {
            _characters.value = LoadState.Loading
            val characters = runCatching { aniListRepository.characters(id) }.getOrDefault(emptyList())
            _characters.value = LoadState.Success(characters)
        }
        viewModelScope.launch {
            _animeDirectors.value = runCatching { aniListRepository.directors(id) }.getOrDefault(emptyList())
                .map { Person(it.name, it.imageUrl, aniListId = it.id, role = PersonRole.DIRECTING) }
        }
    }

    private fun loadReviews(details: MediaDetails) {
        reviewsJob?.cancel()
        reviewsJob = viewModelScope.launch {
            if (_reviews.value !is ReviewsState.Ready) _reviews.value = ReviewsState.Loading
            for (attempt in 0..REVIEWS_RETRIES) {
                val lookup = runCatching { reviewsRepository.reviews(details, currentLocaleTag()) }.getOrNull()
                if (lookup != null && (lookup.ratings != null || lookup.sources.isNotEmpty())) {
                    _reviews.value = ReviewsState.Ready(lookup.ratings, lookup.sources)
                } else if (_reviews.value !is ReviewsState.Ready) {
                    _reviews.value = if (lookup?.complete == true) ReviewsState.Hidden else ReviewsState.Loading
                }
                if (lookup?.complete == true) return@launch
                delay(REVIEWS_RETRY_MS * (attempt + 1))
            }
            if (_reviews.value == ReviewsState.Loading) _reviews.value = ReviewsState.Hidden
        }
    }

    fun saveAniList(status: AniListStatus? = null, progress: Int? = null, score: Double? = null) {
        val ready = _aniList.value as? TrackerPanelState.Ready<AniListMedia> ?: return
        _aniList.value = ready.copy(saving = true)
        viewModelScope.launch {
            _aniList.value = runCatching { aniListRepository.save(ready.media.id, status, progress, score) }.fold(
                onSuccess = { entry -> TrackerPanelState.Ready(ready.media.copy(entry = entry)) },
                onFailure = { TrackerPanelState.Error(UiText.from(it, Res.string.anilist_error_save_failed)) },
            )
        }
    }

    fun removeFromAniList() {
        val ready = _aniList.value as? TrackerPanelState.Ready<AniListMedia> ?: return
        _aniList.value = ready.copy(saving = true)
        viewModelScope.launch {
            _aniList.value = runCatching { aniListRepository.delete(ready.media.id) }.fold(
                onSuccess = { TrackerPanelState.Ready(ready.media.copy(entry = null)) },
                onFailure = { TrackerPanelState.Error(UiText.from(it, Res.string.anilist_error_remove_failed)) },
            )
        }
    }

    fun saveMyAnimeList(status: MyAnimeListStatus? = null, progress: Int? = null, score: Int? = null) {
        val ready = _myAnimeList.value as? TrackerPanelState.Ready<MyAnimeListMedia> ?: return
        _myAnimeList.value = ready.copy(saving = true)
        viewModelScope.launch {
            _myAnimeList.value = runCatching { myAnimeListRepository.save(ready.media.id, status, progress, score) }.fold(
                onSuccess = { entry -> TrackerPanelState.Ready(ready.media.copy(entry = entry)) },
                onFailure = { TrackerPanelState.Error(UiText.from(it, Res.string.anilist_error_save_failed)) },
            )
        }
    }

    fun removeFromMyAnimeList() {
        val ready = _myAnimeList.value as? TrackerPanelState.Ready<MyAnimeListMedia> ?: return
        _myAnimeList.value = ready.copy(saving = true)
        viewModelScope.launch {
            _myAnimeList.value = runCatching { myAnimeListRepository.delete(ready.media.id) }.fold(
                onSuccess = { TrackerPanelState.Ready(ready.media.copy(entry = null)) },
                onFailure = { TrackerPanelState.Error(UiText.from(it, Res.string.anilist_error_remove_failed)) },
            )
        }
    }

    fun saveKitsu(status: KitsuStatus? = null, progress: Int? = null, score: Double? = null) {
        val ready = _kitsu.value as? TrackerPanelState.Ready<KitsuMedia> ?: return
        _kitsu.value = ready.copy(saving = true)
        viewModelScope.launch {
            _kitsu.value = runCatching { kitsuRepository.save(ready.media, status, progress, score) }.fold(
                onSuccess = { entry -> TrackerPanelState.Ready(ready.media.copy(entry = entry)) },
                onFailure = { TrackerPanelState.Error(UiText.from(it, Res.string.anilist_error_save_failed)) },
            )
        }
    }

    fun removeFromKitsu() {
        val ready = _kitsu.value as? TrackerPanelState.Ready<KitsuMedia> ?: return
        _kitsu.value = ready.copy(saving = true)
        viewModelScope.launch {
            _kitsu.value = runCatching { kitsuRepository.delete(ready.media) }.fold(
                onSuccess = { TrackerPanelState.Ready(ready.media.copy(entry = null)) },
                onFailure = { TrackerPanelState.Error(UiText.from(it, Res.string.anilist_error_remove_failed)) },
            )
        }
    }

    fun saveSimkl(status: SimklStatus? = null, progress: Int? = null, score: Int? = null) {
        val ready = _simkl.value as? TrackerPanelState.Ready<SimklMedia> ?: return
        _simkl.value = ready.copy(saving = true)
        simklJob = viewModelScope.launch {
            _simkl.value = runCatching { simklRepository.save(ready.media, status, progress, score) }.fold(
                onSuccess = { TrackerPanelState.Ready(it) },
                onFailure = { TrackerPanelState.Error(UiText.from(it, Res.string.anilist_error_save_failed)) },
            )
        }
    }

    fun removeFromSimkl() {
        val ready = _simkl.value as? TrackerPanelState.Ready<SimklMedia> ?: return
        _simkl.value = ready.copy(saving = true)
        simklJob = viewModelScope.launch {
            _simkl.value = runCatching { simklRepository.delete(ready.media) }.fold(
                onSuccess = { TrackerPanelState.Ready(it) },
                onFailure = { TrackerPanelState.Error(UiText.from(it, Res.string.anilist_error_remove_failed)) },
            )
        }
    }

    val downloads: StateFlow<Map<String, DownloadInfo>> = downloadRepository.downloads
        .map { list -> list.associateBy { it.key } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _downloadMessage = MutableStateFlow<UiText?>(null)
    val downloadMessage: StateFlow<UiText?> = _downloadMessage.asStateFlow()

    private val downloadMutex = Mutex()

    fun downloadStateOf(target: MediaItem): DownloadInfo? =
        downloads.value[DownloadMetadata.idFor(target.sourceProviderId, target.id)]

    fun download() {
        viewModelScope.launch {
            _downloadMessage.value = null
            if (!downloadOne(item, item.title)) _downloadMessage.value = UiText.Res(Res.string.details_download_no_source, item.title)
        }
    }

    fun downloadEpisode(episode: Episode) {
        viewModelScope.launch {
            _downloadMessage.value = null
            val title = episodeTitle(episode)
            if (!downloadOne(episode.item, title)) _downloadMessage.value = UiText.Res(Res.string.details_download_no_source, title)
        }
    }

    fun downloadSeason(season: Season) {
        viewModelScope.launch {
            _downloadMessage.value = null
            val missing = season.episodes.filter { episode ->
                downloadStateOf(episode.item).let { it == null || it.state == DownloadState.FAILED }
            }
            var added = 0
            missing.forEach { episode -> if (downloadOne(episode.item, episodeTitle(episode))) added++ }
            val failed = missing.size - added
            _downloadMessage.value = when {
                failed > 0 && added == 0 -> UiText.Res(Res.string.details_download_no_source, item.title)
                else -> UiText.Plural(Res.plurals.details_download_added, added)
            }
        }
    }

    private suspend fun downloadOne(target: MediaItem, title: String): Boolean = downloadMutex.withLock {
        val sources = runCatching { aggregator.loadLinks(target) }.getOrDefault(emptyList())
        val playable = sources.filterIsInstance<PlaybackSource.Media3Playable>().firstOrNull() ?: return false
        downloadRepository.download(
            providerId = target.sourceProviderId,
            itemId = target.id,
            uri = playable.uri,
            title = title,
            mimeType = playable.mimeType,
            headers = playable.headers,
            posterUrl = target.posterUrl ?: item.posterUrl,
        )
        true
    }

    private fun episodeTitle(episode: Episode): String {
        val code = "S${episode.seasonNumber}E${episode.episodeNumber}"
        return listOfNotNull("${item.title} · $code", episode.title).joinToString(" – ")
    }

    private companion object {
        const val REVIEWS_RETRIES = 3
        const val REVIEWS_RETRY_MS = 20_000L
        const val MATCH_SEARCH_DEBOUNCE_MS = 350L
    }
}
