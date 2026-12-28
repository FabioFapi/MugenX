package com.rix.mugenx.feature.library

import com.rix.mugenx.core.data.LibraryCategoryRepository
import com.rix.mugenx.core.data.LibraryCategory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.data.LibraryEntry
import com.rix.mugenx.core.data.LibraryRepository
import com.rix.mugenx.core.data.LibraryStatus
import com.rix.mugenx.core.data.anilist.AniListListItem
import com.rix.mugenx.core.data.anilist.AniListRepository
import com.rix.mugenx.core.data.anilist.AniListUser
import com.rix.mugenx.core.data.kitsu.KitsuListItem
import com.rix.mugenx.core.data.kitsu.KitsuRepository
import com.rix.mugenx.core.data.kitsu.KitsuUser
import com.rix.mugenx.core.data.simkl.SimklItem
import com.rix.mugenx.core.data.simkl.SimklRepository
import com.rix.mugenx.core.data.simkl.SimklUser
import com.rix.mugenx.core.data.myanimelist.MyAnimeListListItem
import com.rix.mugenx.core.data.myanimelist.MyAnimeListRepository
import com.rix.mugenx.core.data.myanimelist.MyAnimeListUser
import com.rix.mugenx.core.model.MediaItem
import com.rix.mugenx.core.network.AppPreferences
import com.rix.mugenx.core.network.ContentLayoutOption
import com.rix.mugenx.core.network.LibrarySortOption
import com.rix.mugenx.core.network.SettingsRepository
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.UiText
import com.rix.mugenx.core.ui.state.LoadState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Library state: local library entries from the database, the user categories and their titles,
 * the remembered sort order and the AniList, MyAnimeList, Kitsu and Simkl lists, each downloaded again
 * every time its tab is opened.
 */

class LibraryViewModel(
    private val libraryRepository: LibraryRepository,
    private val settingsRepository: SettingsRepository,
    private val aniListRepository: AniListRepository,
    private val categoryRepository: LibraryCategoryRepository,
    private val myAnimeListRepository: MyAnimeListRepository,
    private val kitsuRepository: KitsuRepository,
    private val simklRepository: SimklRepository,
) : ViewModel() {

    val categories: StateFlow<List<LibraryCategory>> = categoryRepository.observeCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val assignments: StateFlow<Map<String, Set<Long>>> = categoryRepository.observeAssignments()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun createCategory(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { categoryRepository.create(name) }
    }

    fun renameCategory(id: Long, name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { categoryRepository.rename(id, name) }
    }

    fun setCategories(item: MediaItem, categoryIds: Set<Long>) {
        viewModelScope.launch { categoryRepository.setCategories(item, categoryIds) }
    }

    fun deleteCategory(id: Long) {
        viewModelScope.launch { categoryRepository.delete(id) }
    }

    val entries: StateFlow<LoadState<List<LibraryEntry>>> = libraryRepository.observeWatchlist()
        .map<List<LibraryEntry>, LoadState<List<LibraryEntry>>> { LoadState.Success(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LoadState.Loading)

    val preferences: StateFlow<AppPreferences> = settingsRepository.preferences

    val aniListUser: StateFlow<AniListUser?> = aniListRepository.user

    private val _aniList = MutableStateFlow<LoadState<List<AniListListItem>>>(LoadState.Loading)
    val aniList: StateFlow<LoadState<List<AniListListItem>>> = _aniList.asStateFlow()

    private var aniListJob: Job? = null

    val myAnimeListUser: StateFlow<MyAnimeListUser?> = myAnimeListRepository.user
        .map { it.takeIf { myAnimeListRepository.enabled } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, myAnimeListRepository.user.value.takeIf { myAnimeListRepository.enabled })

    private val _myAnimeList = MutableStateFlow<LoadState<List<MyAnimeListListItem>>>(LoadState.Loading)
    val myAnimeList: StateFlow<LoadState<List<MyAnimeListListItem>>> = _myAnimeList.asStateFlow()

    private var myAnimeListJob: Job? = null

    val kitsuUser: StateFlow<KitsuUser?> = kitsuRepository.user

    private val _kitsu = MutableStateFlow<LoadState<List<KitsuListItem>>>(LoadState.Loading)
    val kitsu: StateFlow<LoadState<List<KitsuListItem>>> = _kitsu.asStateFlow()

    private var kitsuJob: Job? = null

    val simklUser: StateFlow<SimklUser?> = simklRepository.user
        .map { it.takeIf { simklRepository.enabled } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, simklRepository.user.value.takeIf { simklRepository.enabled })

    private val _simkl = MutableStateFlow<LoadState<List<SimklItem>>>(LoadState.Loading)
    val simkl: StateFlow<LoadState<List<SimklItem>>> = _simkl.asStateFlow()

    private var simklJob: Job? = null

    fun setStatus(item: MediaItem, status: LibraryStatus) {
        viewModelScope.launch { libraryRepository.setStatus(item, status) }
    }

    fun setSort(option: LibrarySortOption) = settingsRepository.setLibrarySort(option)

    fun setLayout(option: ContentLayoutOption) = settingsRepository.setLibraryLayout(option)

    fun remove(item: MediaItem) {
        viewModelScope.launch { libraryRepository.remove(item) }
    }

    init {
        viewModelScope.launch {
            aniListRepository.user.map { it?.id }.distinctUntilChanged().drop(1).collect {
                aniListJob?.cancel()
                aniListJob = null
                _aniList.value = LoadState.Loading
            }
        }
        viewModelScope.launch {
            myAnimeListRepository.user.map { it?.id }.distinctUntilChanged().drop(1).collect {
                myAnimeListJob?.cancel()
                myAnimeListJob = null
                _myAnimeList.value = LoadState.Loading
            }
        }
        viewModelScope.launch {
            kitsuRepository.user.map { it?.id }.distinctUntilChanged().drop(1).collect {
                kitsuJob?.cancel()
                kitsuJob = null
                _kitsu.value = LoadState.Loading
            }
        }
        viewModelScope.launch {
            simklRepository.user.map { it?.id }.distinctUntilChanged().drop(1).collect {
                simklJob?.cancel()
                simklJob = null
                _simkl.value = LoadState.Loading
            }
        }
    }

    fun refreshAniList() = loadAniList(showLoading = _aniList.value !is LoadState.Success)

    fun loadAniList() = loadAniList(showLoading = true)

    private fun loadAniList(showLoading: Boolean) {
        if (aniListJob?.isActive == true) return
        if (showLoading) _aniList.value = LoadState.Loading
        aniListJob = viewModelScope.launch {
            val previous = _aniList.value
            _aniList.value = runCatching { aniListRepository.list() }.fold(
                onSuccess = { LoadState.Success(it) },
                onFailure = { previous as? LoadState.Success ?: LoadState.Error(UiText.from(it, Res.string.anilist_error_unavailable)) },
            )
        }
    }

    fun refreshKitsu() = loadKitsu(showLoading = _kitsu.value !is LoadState.Success)

    fun loadKitsu() = loadKitsu(showLoading = true)

    private fun loadKitsu(showLoading: Boolean) {
        if (kitsuJob?.isActive == true) return
        if (showLoading) _kitsu.value = LoadState.Loading
        kitsuJob = viewModelScope.launch {
            val previous = _kitsu.value
            _kitsu.value = runCatching { kitsuRepository.list() }.fold(
                onSuccess = { LoadState.Success(it) },
                onFailure = { previous as? LoadState.Success ?: LoadState.Error(UiText.from(it, Res.string.kitsu_error_unavailable)) },
            )
        }
    }

    fun refreshSimkl() = loadSimkl(showLoading = _simkl.value !is LoadState.Success)

    fun loadSimkl() = loadSimkl(showLoading = true)

    private fun loadSimkl(showLoading: Boolean) {
        if (simklJob?.isActive == true) return
        if (showLoading) _simkl.value = LoadState.Loading
        simklJob = viewModelScope.launch {
            val previous = _simkl.value
            _simkl.value = runCatching { simklRepository.list() }.fold(
                onSuccess = { LoadState.Success(it) },
                onFailure = { previous as? LoadState.Success ?: LoadState.Error(UiText.from(it, Res.string.simkl_error_unavailable)) },
            )
        }
    }

    fun refreshMyAnimeList() = loadMyAnimeList(showLoading = _myAnimeList.value !is LoadState.Success)

    fun loadMyAnimeList() = loadMyAnimeList(showLoading = true)

    private fun loadMyAnimeList(showLoading: Boolean) {
        if (myAnimeListJob?.isActive == true) return
        if (showLoading) _myAnimeList.value = LoadState.Loading
        myAnimeListJob = viewModelScope.launch {
            val previous = _myAnimeList.value
            _myAnimeList.value = runCatching { myAnimeListRepository.list() }.fold(
                onSuccess = { LoadState.Success(it) },
                onFailure = { previous as? LoadState.Success ?: LoadState.Error(UiText.from(it, Res.string.mal_error_unavailable)) },
            )
        }
    }
}
