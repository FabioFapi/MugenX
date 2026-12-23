package com.rix.mugenx.feature.settings.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.data.HistoryEntry
import com.rix.mugenx.core.data.PlaybackProgressRepository
import com.rix.mugenx.core.data.WatchStats
import com.rix.mugenx.core.network.AppPreferences
import com.rix.mugenx.core.network.SettingsRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Stats and history settings: watch statistics (with the titles in progress), the history grouped
 * by day ([groupHistory]), removing rows (with undo) or clearing the history, and the incognito
 * switch.
 */
class StatsSettingsViewModel(
    private val progress: PlaybackProgressRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    val history: StateFlow<List<HistoryDay>?> = progress.observeHistory()
        .map(::groupHistory)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val stats: StateFlow<WatchStats?> = progress.observeStats()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val inProgress: StateFlow<Int?> = progress.observeContinueWatching()
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val preferences: StateFlow<AppPreferences> = settings.preferences

    private val _removed = MutableSharedFlow<List<HistoryEntry>>(extraBufferCapacity = 1)

    val removed: SharedFlow<List<HistoryEntry>> = _removed.asSharedFlow()

    fun remove(group: HistoryGroup) {
        viewModelScope.launch {
            progress.hideFromHistory(group.entries)
            _removed.tryEmit(group.entries)
        }
    }

    fun undoRemove(entries: List<HistoryEntry>) {
        viewModelScope.launch { progress.restoreToHistory(entries) }
    }

    fun clear() {
        viewModelScope.launch { progress.clearHistory() }
    }

    fun setIncognito(enabled: Boolean) = settings.setIncognito(enabled)
}
