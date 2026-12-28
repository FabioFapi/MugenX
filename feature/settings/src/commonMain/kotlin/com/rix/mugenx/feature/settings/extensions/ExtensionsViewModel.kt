package com.rix.mugenx.feature.settings.extensions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.data.AddRepositoryResult
import com.rix.mugenx.core.data.AdultContentRepository
import com.rix.mugenx.core.data.CatalogEntry
import com.rix.mugenx.core.data.ExtensionEntry
import com.rix.mugenx.core.data.ExtensionRepository
import com.rix.mugenx.core.data.InstallPluginResult
import com.rix.mugenx.core.data.PluginLoader
import com.rix.mugenx.core.data.PluginUpdate
import com.rix.mugenx.core.data.PluginUpdater
import com.rix.mugenx.core.data.findPluginUpdates
import com.rix.mugenx.core.database.ExtensionRepositoryEntity
import com.rix.mugenx.core.database.InstalledPluginEntity
import com.rix.mugenx.core.network.SettingsRepository
import com.rix.mugenx.core.resources.UiText
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Extensions settings state: repositories and the add repository flow (also started from a
 * mugenx://repo link), the catalog of every plugin offered by the repositories (and the ones that
 * could not be read), the search text and filters of the plugin pages, installed plugins with their
 * available updates and load errors, install, update and uninstall actions, and the automatic
 * update setting. The pages themselves (a repository, Installed plugins) are built from these
 * flows by buildPluginSections.
 */

sealed interface AddRepositoryUiState {
    data object Idle : AddRepositoryUiState
    data object Loading : AddRepositoryUiState
    data class Error(val message: UiText) : AddRepositoryUiState
}

data class CatalogUiState(
    val loading: Boolean = false,
    val entries: List<CatalogEntry> = emptyList(),
    val failedRepositoryUrls: Set<String> = emptySet(),
)

class ExtensionsViewModel(
    private val extensionRepository: ExtensionRepository,
    private val pluginLoader: PluginLoader,
    private val pluginUpdater: PluginUpdater,
    private val settings: SettingsRepository,
    private val linkRequests: RepositoryLinkRequests,
    adultContent: AdultContentRepository,
) : ViewModel() {

    val repositories: StateFlow<List<ExtensionRepositoryEntity>> = extensionRepository.observeRepositories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val installed: StateFlow<List<InstalledPluginEntity>> = pluginLoader.observeInstalledProviderIds()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val autoUpdate: StateFlow<Boolean> = settings.preferences.map { it.pluginAutoUpdate }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), settings.preferences.value.pluginAutoUpdate)

    val showAdultContent: StateFlow<Boolean> = adultContent.shown
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val pendingRepositoryLink: StateFlow<String?> = linkRequests.pending

    val loadErrors: StateFlow<Map<String, String>> = pluginLoader.loadErrors

    private val catalogEntries = MutableStateFlow<List<CatalogEntry>>(emptyList())
    private val failedRepositories = MutableStateFlow<Set<String>>(emptySet())
    private val catalogLoading = MutableStateFlow(false)
    private val _filters = MutableStateFlow(ExtensionFilters())
    val filters: StateFlow<ExtensionFilters> = _filters.asStateFlow()

    val catalog: StateFlow<CatalogUiState> = combine(catalogEntries, failedRepositories, catalogLoading) { entries, failed, loading ->
        CatalogUiState(loading = loading, entries = entries, failedRepositoryUrls = failed)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CatalogUiState())

    val updates: StateFlow<List<PluginUpdate>> = combine(installed, catalogEntries, ::findPluginUpdates)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _addState = MutableStateFlow<AddRepositoryUiState>(AddRepositoryUiState.Idle)
    val addState: StateFlow<AddRepositoryUiState> = _addState.asStateFlow()

    private val _busyIds = MutableStateFlow<Set<String>>(emptySet())
    val busyIds: StateFlow<Set<String>> = _busyIds.asStateFlow()

    private val _installError = MutableStateFlow<UiText?>(null)
    val installError: StateFlow<UiText?> = _installError.asStateFlow()

    private var catalogJob: Job? = null

    init {
        viewModelScope.launch {
            extensionRepository.observeRepositories()
                .map { list -> list.map { it.url }.toSet() }
                .distinctUntilChanged()
                .collect { refreshCatalog() }
        }
    }

    fun refreshCatalog() {
        catalogJob?.cancel()
        catalogJob = viewModelScope.launch {
            catalogLoading.value = true
            val snapshot = pluginUpdater.fetchCatalog()
            catalogEntries.value = snapshot.entries
            failedRepositories.value = snapshot.failedRepositoryUrls
            catalogLoading.value = false
        }
    }

    fun setQuery(query: String) = _filters.update { it.copy(query = query) }

    fun updateFilters(transform: (ExtensionFilters) -> ExtensionFilters) = _filters.update(transform)

    fun resetFilters() {
        _filters.value = ExtensionFilters()
    }

    fun setAutoUpdate(enabled: Boolean) = settings.setPluginAutoUpdate(enabled)

    fun addRepository(url: String, name: String?) {
        viewModelScope.launch {
            _addState.value = AddRepositoryUiState.Loading
            when (val result = extensionRepository.addRepository(url.trim(), name)) {
                is AddRepositoryResult.Success -> _addState.value = AddRepositoryUiState.Idle
                is AddRepositoryResult.Error -> _addState.value = AddRepositoryUiState.Error(result.message)
            }
        }
    }

    fun confirmRepositoryLink(url: String) {
        linkRequests.consume()
        addRepository(url, null)
    }

    fun dismissRepositoryLink() = linkRequests.consume()

    fun dismissError() {
        _addState.value = AddRepositoryUiState.Idle
    }

    fun removeRepository(entity: ExtensionRepositoryEntity) {
        viewModelScope.launch { extensionRepository.remove(entity) }
    }

    fun install(repositoryUrl: String, entry: ExtensionEntry) {
        viewModelScope.launch { runInstall(entry.id) { pluginLoader.install(repositoryUrl, entry) } }
    }

    fun update(update: PluginUpdate) {
        viewModelScope.launch { runInstall(update.entry.id) { pluginUpdater.update(update) } }
    }

    fun updateAll(targets: List<PluginUpdate> = updates.value) {
        viewModelScope.launch {
            targets.forEach { update -> runInstall(update.entry.id) { pluginUpdater.update(update) } }
        }
    }

    fun uninstall(providerId: String) {
        viewModelScope.launch { pluginLoader.uninstall(providerId) }
    }

    fun dismissInstallError() {
        _installError.value = null
    }

    private suspend fun runInstall(id: String, block: suspend () -> InstallPluginResult) {
        if (id in _busyIds.value) return
        _busyIds.update { it + id }
        val result = block()
        _busyIds.update { it - id }
        if (result is InstallPluginResult.Error) _installError.value = result.message
    }
}
