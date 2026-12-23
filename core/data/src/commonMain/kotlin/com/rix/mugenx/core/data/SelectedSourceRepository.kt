package com.rix.mugenx.core.data

import com.rix.mugenx.core.network.SettingsRepository
import com.rix.mugenx.core.providerapi.ProviderCapability
import com.rix.mugenx.core.providerapi.ProviderMetadata
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * The source shown by Home and the catalog: one setting and one rule, so both always show the
 * same source. The sources to pick from are the enabled providers with Home sections; the
 * selected one is the saved choice while it is among them, otherwise the first of them.
 */
class SelectedSourceRepository(
    registry: ProviderRegistry,
    private val settingsRepository: SettingsRepository,
) {
    val sources: Flow<List<ProviderMetadata>> = registry.enabledProvidersFlow()
        .map { providers -> providers.map { it.metadata }.filter { ProviderCapability.HOME_SECTIONS in it.capabilities } }
        .distinctUntilChanged()

    val selectedSourceId: Flow<String?> = combine(settingsRepository.preferences, sources) { preferences, available ->
        preferences.homeProviderFilter?.takeIf { id -> available.any { it.id == id } } ?: available.firstOrNull()?.id
    }.distinctUntilChanged()

    fun select(providerId: String) = settingsRepository.setHomeProviderFilter(providerId)
}
