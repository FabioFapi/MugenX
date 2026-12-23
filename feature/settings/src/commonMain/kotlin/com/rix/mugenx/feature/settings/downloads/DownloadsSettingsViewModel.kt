package com.rix.mugenx.feature.settings.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.common.ioDispatcher
import com.rix.mugenx.core.network.AppPreferences
import com.rix.mugenx.core.network.SettingsRepository
import com.rix.mugenx.core.network.SettingsSection
import com.rix.mugenx.core.player.CacheRepository
import com.rix.mugenx.core.player.DownloadRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DownloadSpace(val usedBytes: Long = 0, val count: Int = 0, val freeBytes: Long = 0)

/** Downloads and storage settings, with the space used by downloads and by the streaming cache. */
class DownloadsSettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val cacheRepository: CacheRepository,
    private val downloadRepository: DownloadRepository,
) : ViewModel() {

    val preferences: StateFlow<AppPreferences> = settingsRepository.preferences

    val downloadSpace: StateFlow<DownloadSpace> = downloadRepository.downloads
        .map { list -> DownloadSpace(list.sumOf { it.bytes }, list.size, downloadRepository.freeBytes()) }
        .flowOn(ioDispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DownloadSpace())

    private val _cacheSizeBytes = MutableStateFlow(0L)
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes.asStateFlow()

    init {
        refreshCacheSize()
    }

    fun setMaxParallelDownloads(count: Int) = settingsRepository.setMaxParallelDownloads(count)
    fun setDownloadOnlyOnWifi(enabled: Boolean) = settingsRepository.setDownloadOnlyOnWifi(enabled)
    fun setDeleteWatchedDownloads(enabled: Boolean) = settingsRepository.setDeleteWatchedDownloads(enabled)
    fun setAutoDownloadNewEpisodes(enabled: Boolean) = settingsRepository.setAutoDownloadNewEpisodes(enabled)
    fun setDownloadFolder(folder: String?) = settingsRepository.setDownloadFolder(folder)
    fun resetToDefaults() = settingsRepository.resetSection(SettingsSection.DOWNLOADS)

    fun clearCache() {
        viewModelScope.launch(ioDispatcher) {
            cacheRepository.clear()
            _cacheSizeBytes.value = cacheRepository.sizeBytes()
        }
    }

    private fun refreshCacheSize() {
        viewModelScope.launch(ioDispatcher) { _cacheSizeBytes.value = cacheRepository.sizeBytes() }
    }
}
