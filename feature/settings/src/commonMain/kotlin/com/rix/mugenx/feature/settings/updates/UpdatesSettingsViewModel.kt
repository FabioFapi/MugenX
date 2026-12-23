package com.rix.mugenx.feature.settings.updates

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.data.update.UpdateConfig
import com.rix.mugenx.core.data.update.UpdateManager
import com.rix.mugenx.core.data.update.UpdateState
import com.rix.mugenx.core.network.SettingsRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** App updates page: check, download and install of a new version, automatic check at start. */
class UpdatesSettingsViewModel(
    private val updateManager: UpdateManager,
    private val settings: SettingsRepository,
) : ViewModel() {

    val updateState: StateFlow<UpdateState> = updateManager.state
    val updateConfig: UpdateConfig = updateManager.config

    val autoCheck: StateFlow<Boolean> = settings.preferences.map { it.appUpdateCheck }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), settings.preferences.value.appUpdateCheck)

    fun setAutoCheck(enabled: Boolean) = settings.setAppUpdateCheck(enabled)

    fun onUpdateClick() {
        when (val state = updateState.value) {
            is UpdateState.Available -> updateManager.downloadAndInstall(state.info)
            is UpdateState.Error -> state.info?.let(updateManager::downloadAndInstall) ?: updateManager.check()
            UpdateState.Idle, UpdateState.UpToDate -> updateManager.check()
            else -> Unit
        }
    }
}
