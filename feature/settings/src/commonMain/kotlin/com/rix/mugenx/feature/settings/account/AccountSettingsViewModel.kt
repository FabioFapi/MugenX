package com.rix.mugenx.feature.settings.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.data.anilist.AniListRepository
import com.rix.mugenx.core.data.anilist.AniListUser
import com.rix.mugenx.core.data.myanimelist.MyAnimeListRepository
import com.rix.mugenx.core.data.myanimelist.MyAnimeListUser
import com.rix.mugenx.core.network.AppPreferences
import com.rix.mugenx.core.network.SettingsRepository
import com.rix.mugenx.core.resources.UiText
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Account settings state: AniList and MyAnimeList accounts and their automatic progress updates.
 */

class AccountSettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val aniListRepository: AniListRepository,
    private val myAnimeListRepository: MyAnimeListRepository,
) : ViewModel() {
    val preferences: StateFlow<AppPreferences> = settingsRepository.preferences

    val aniListUser: StateFlow<AniListUser?> = aniListRepository.user
    val aniListLoginMessage: StateFlow<UiText?> = aniListRepository.loginMessage
    val aniListAuthorizeUrl: String get() = aniListRepository.authorizeUrl

    fun logoutAniList() {
        viewModelScope.launch { aniListRepository.logout() }
    }

    fun completeAniListLogin(address: String) {
        viewModelScope.launch { aniListRepository.handleRedirect(address) }
    }

    fun dismissAniListMessage() = aniListRepository.clearLoginMessage()

    fun setAniListAutoProgress(enabled: Boolean) = settingsRepository.setAniListAutoProgress(enabled)

    val myAnimeListEnabled: Boolean get() = myAnimeListRepository.enabled
    val myAnimeListUser: StateFlow<MyAnimeListUser?> = myAnimeListRepository.user
    val myAnimeListLoginMessage: StateFlow<UiText?> = myAnimeListRepository.loginMessage

    fun startMyAnimeListLogin(open: (String) -> Unit) {
        viewModelScope.launch { open(myAnimeListRepository.authorizeUrl()) }
    }

    fun logoutMyAnimeList() {
        viewModelScope.launch { myAnimeListRepository.logout() }
    }

    fun completeMyAnimeListLogin(address: String) {
        viewModelScope.launch { myAnimeListRepository.handleRedirect(address) }
    }

    fun dismissMyAnimeListMessage() = myAnimeListRepository.clearLoginMessage()

    fun setMyAnimeListAutoProgress(enabled: Boolean) = settingsRepository.setMyAnimeListAutoProgress(enabled)
}
