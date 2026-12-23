package com.rix.mugenx.feature.profiles

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.data.profile.Profile
import com.rix.mugenx.core.data.profile.ProfileRepository
import com.rix.mugenx.core.sync.SyncManager
import com.rix.mugenx.core.sync.SyncPhase
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ProfilesUiState(
    val profiles: List<Profile> = emptyList(),
    val activeId: String? = null,
    val welcome: Boolean = false,
    val syncing: Boolean = false,
) {
    val loading: Boolean get() = activeId == null
    val canAdd: Boolean get() = profiles.size < MAX_PROFILES

    companion object {
        const val MAX_PROFILES = 8
    }
}

/** The "Who's watching?" page: choosing, adding, editing and deleting profiles. */
class ProfilesViewModel(
    private val repository: ProfileRepository,
    sync: SyncManager,
) : ViewModel() {
    val uiState: StateFlow<ProfilesUiState> =
        combine(repository.profiles, repository.activeProfile, sync.activeAccountId, sync.status) { profiles, active, account, status ->
            ProfilesUiState(
                profiles = profiles,
                activeId = active.id,
                welcome = account == null && profiles.size == 1 && profiles.single().name == null,
                syncing = account != null && status.phase == SyncPhase.SYNCING,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfilesUiState())

    fun select(id: String, leave: suspend () -> Unit, onSelected: () -> Unit) {
        viewModelScope.launch {
            if (repository.activeProfile.first().id != id) {
                leave()
                repository.select(id)
                repository.activeProfile.first { it.id == id }
            }
            onSelected()
        }
    }

    fun save(profile: Profile?, name: String, avatar: Int, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            if (profile == null) repository.create(name, avatar) else repository.edit(profile.id, name, avatar)
            onSaved()
        }
    }

    fun delete(profile: Profile, leave: suspend () -> Unit) {
        viewModelScope.launch {
            if (repository.activeProfile.first().id == profile.id) leave()
            repository.delete(profile.id)
        }
    }
}
