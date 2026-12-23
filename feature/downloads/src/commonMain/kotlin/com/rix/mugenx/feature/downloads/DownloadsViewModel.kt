package com.rix.mugenx.feature.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.player.DownloadInfo
import com.rix.mugenx.core.player.DownloadRepository
import com.rix.mugenx.core.player.DownloadState
import com.rix.mugenx.core.ui.state.LoadState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/**
 * Downloads state: the list with progress and size, space used and free, and the multi-selection
 * used to delete several downloads at once. Pause, resume, retry and removal go to the
 * download service through [DownloadRepository].
 */

data class DownloadsUiState(
    val downloads: List<DownloadInfo>,
    val usedBytes: Long,
    val freeBytes: Long,
)

class DownloadsViewModel(
    private val downloadRepository: DownloadRepository,
) : ViewModel() {

    val state: StateFlow<LoadState<DownloadsUiState>> = downloadRepository.downloads
        .map<List<DownloadInfo>, LoadState<DownloadsUiState>> { list ->
            LoadState.Success(DownloadsUiState(list, list.sumOf { it.bytes }, downloadRepository.freeBytes()))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LoadState.Loading)

    private val _selection = MutableStateFlow<Set<String>>(emptySet())

    val selection: StateFlow<Set<String>> = combine(_selection, downloadRepository.downloads) { selected, list ->
        selected.intersect(list.map { it.id }.toSet())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun toggleSelection(id: String) = _selection.update { if (id in it) it - id else it + id }

    fun selectAll() = _selection.update { downloadRepository.downloads.value.map { it.id }.toSet() }

    fun clearSelection() = _selection.update { emptySet() }

    fun deleteSelected() {
        selection.value.forEach(downloadRepository::remove)
        clearSelection()
    }

    fun remove(id: String) = downloadRepository.remove(id)

    fun togglePause(download: DownloadInfo) = when (download.state) {
        DownloadState.PAUSED -> downloadRepository.resume(download.id)
        DownloadState.FAILED -> downloadRepository.retry(download.id)
        else -> downloadRepository.pause(download.id)
    }
}
