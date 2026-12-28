package com.rix.mugenx.feature.settings.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.data.anilist.AniListRepository
import com.rix.mugenx.core.data.anilist.AniListUser
import com.rix.mugenx.core.data.kitsu.KitsuRepository
import com.rix.mugenx.core.data.kitsu.KitsuUser
import com.rix.mugenx.core.data.myanimelist.MyAnimeListRepository
import com.rix.mugenx.core.data.myanimelist.MyAnimeListUser
import com.rix.mugenx.core.data.simkl.SimklRepository
import com.rix.mugenx.core.data.simkl.SimklSignInCode
import com.rix.mugenx.core.data.simkl.SimklUser
import com.rix.mugenx.core.network.AppPreferences
import com.rix.mugenx.core.network.SettingsRepository
import com.rix.mugenx.core.resources.UiText
import com.rix.mugenx.core.resources.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Account settings state: AniList, MyAnimeList, Kitsu and Simkl accounts and their automatic progress updates.
 */

sealed interface SimklLoginState {
    data object Requesting : SimklLoginState
    data class Waiting(val code: SimklSignInCode) : SimklLoginState
    data class Failed(val message: UiText) : SimklLoginState
}

class AccountSettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val aniListRepository: AniListRepository,
    private val myAnimeListRepository: MyAnimeListRepository,
    private val kitsuRepository: KitsuRepository,
    private val simklRepository: SimklRepository,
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

    val kitsuUser: StateFlow<KitsuUser?> = kitsuRepository.user

    private val _kitsuSigningIn = MutableStateFlow(false)
    val kitsuSigningIn: StateFlow<Boolean> = _kitsuSigningIn.asStateFlow()

    private val _kitsuLoginMessage = MutableStateFlow<UiText?>(null)
    val kitsuLoginMessage: StateFlow<UiText?> = _kitsuLoginMessage.asStateFlow()

    fun signInKitsu(email: String, password: String) {
        if (_kitsuSigningIn.value) return
        _kitsuSigningIn.value = true
        _kitsuLoginMessage.value = null
        viewModelScope.launch {
            runCatching { kitsuRepository.login(email, password) }
                .onFailure { _kitsuLoginMessage.value = UiText.from(it, Res.string.kitsu_error_unavailable) }
            _kitsuSigningIn.value = false
        }
    }

    fun dismissKitsuMessage() {
        _kitsuLoginMessage.value = null
    }

    fun logoutKitsu() {
        viewModelScope.launch { kitsuRepository.logout() }
    }

    fun setKitsuAutoProgress(enabled: Boolean) = settingsRepository.setKitsuAutoProgress(enabled)

    val simklEnabled: Boolean get() = simklRepository.enabled
    val simklUser: StateFlow<SimklUser?> = simklRepository.user

    private val _simklLogin = MutableStateFlow<SimklLoginState?>(null)
    val simklLogin: StateFlow<SimklLoginState?> = _simklLogin.asStateFlow()
    private var simklJob: Job? = null

    fun startSimklLogin() {
        simklJob?.cancel()
        _simklLogin.value = SimklLoginState.Requesting
        simklJob = viewModelScope.launch {
            try {
                val code = simklRepository.requestCode()
                _simklLogin.value = SimklLoginState.Waiting(code)
                simklRepository.awaitApproval(code)
                _simklLogin.value = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _simklLogin.value = SimklLoginState.Failed(UiText.from(e, Res.string.simkl_error_unavailable))
            }
        }
    }

    fun cancelSimklLogin() {
        simklJob?.cancel()
        _simklLogin.value = null
    }

    fun logoutSimkl() {
        viewModelScope.launch { simklRepository.logout() }
    }

    fun setSimklAutoProgress(enabled: Boolean) = settingsRepository.setSimklAutoProgress(enabled)
}
