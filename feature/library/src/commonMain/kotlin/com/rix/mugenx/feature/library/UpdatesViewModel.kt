package com.rix.mugenx.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.data.TitleUpdate
import com.rix.mugenx.core.data.TitleUpdateScheduler
import com.rix.mugenx.core.data.TitleUpdatesRepository
import com.rix.mugenx.core.network.AppPreferences
import com.rix.mugenx.core.network.SettingsRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Updates tab: saved titles with new episodes found by the periodic check. */
class UpdatesViewModel(
    private val updates: TitleUpdatesRepository,
    private val scheduler: TitleUpdateScheduler,
    private val settings: SettingsRepository,
) : ViewModel() {
    val titles: StateFlow<List<TitleUpdate>?> = updates.observeUpdates()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val preferences: StateFlow<AppPreferences> = settings.preferences

    fun checkNow() = scheduler.checkNow()

    fun markAllSeen() {
        viewModelScope.launch { updates.markAllSeen() }
    }

    fun setAutoCheck(enabled: Boolean) = settings.setEpisodeUpdateCheck(enabled)
}
