package com.rix.mugenx.feature.settings.advanced

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.common.ioDispatcher
import com.rix.mugenx.core.data.clearSiteCookies
import com.rix.mugenx.core.network.AppPreferences
import com.rix.mugenx.core.network.DnsProviderOption
import com.rix.mugenx.core.network.SettingsRepository
import com.rix.mugenx.core.network.SettingsSection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Advanced settings: network (DNS, user agent, verbose log) and the cookies of the sites. */
class AdvancedSettingsViewModel(
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    val preferences: StateFlow<AppPreferences> = settingsRepository.preferences

    private val _cookiesCleared = MutableStateFlow(false)
    val cookiesCleared: StateFlow<Boolean> = _cookiesCleared.asStateFlow()

    fun setDnsProvider(option: DnsProviderOption) = settingsRepository.setDnsProvider(option)
    fun setUserAgent(userAgent: String?) = settingsRepository.setUserAgent(userAgent)
    fun setVerboseNetworkLog(enabled: Boolean) = settingsRepository.setVerboseNetworkLog(enabled)
    fun resetToDefaults() = settingsRepository.resetSection(SettingsSection.NETWORK)

    fun clearCookies() {
        viewModelScope.launch(ioDispatcher) {
            clearSiteCookies()
            _cookiesCleared.value = true
        }
    }
}
