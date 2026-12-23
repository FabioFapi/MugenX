package com.rix.mugenx.feature.settings.providers

import com.rix.mugenx.core.providerapi.ProviderSetting
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rix.mugenx.core.data.ProviderRegistry
import com.rix.mugenx.core.data.ProviderToggleState
import com.rix.mugenx.core.model.SearchQuery
import com.rix.mugenx.core.resources.*
import com.rix.mugenx.core.resources.UiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Providers settings state: enabled states and provider connectivity tests.
 */

data class ProviderTestResult(val providerId: String, val success: Boolean, val message: UiText)

class ProvidersSettingsViewModel(
    private val providerRegistry: ProviderRegistry,
) : ViewModel() {

    val providerToggles: StateFlow<List<ProviderToggleState>> = providerRegistry.providerToggleStatesFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _testResults = MutableStateFlow<Map<String, ProviderTestResult>>(emptyMap())
    val testResults: StateFlow<Map<String, ProviderTestResult>> = _testResults.asStateFlow()

    private val _isTesting = MutableStateFlow(false)
    val isTesting: StateFlow<Boolean> = _isTesting.asStateFlow()

    fun settingsOf(providerId: String): List<ProviderSetting> =
        providerRegistry.get(providerId)?.let { runCatching { it.settings() }.getOrNull() }.orEmpty()

    fun settingValue(providerId: String, key: String): String? = providerRegistry.storageFor(providerId).getString(key)

    fun setSettingValue(providerId: String, key: String, value: String?) {
        providerRegistry.storageFor(providerId).putString(key, value)
        providerRegistry.get(providerId)?.let { provider -> runCatching { provider.onSettingsChanged() } }
    }

    fun setProviderEnabled(providerId: String, enabled: Boolean) {
        viewModelScope.launch { providerRegistry.setEnabled(providerId, enabled) }
    }

    fun testProviders() {
        viewModelScope.launch {
            _isTesting.value = true
            _testResults.value = emptyMap()
            for (provider in providerRegistry.all()) {
                val result = runCatching { provider.search(SearchQuery(text = "test", page = 1)) }
                    .fold(
                        onSuccess = { ProviderTestResult(provider.metadata.id, true, UiText.Res(Res.string.settings_provider_test_ok, it.items.size)) },
                        onFailure = { ProviderTestResult(provider.metadata.id, false, UiText.from(it, Res.string.common_error)) },
                    )
                _testResults.value = _testResults.value + (provider.metadata.id to result)
            }
            _isTesting.value = false
        }
    }
}
