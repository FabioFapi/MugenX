package com.rix.mugenx.core.data

import com.rix.mugenx.core.providerapi.KeyValueStorage
import com.rix.mugenx.core.database.ProviderStateDao
import com.rix.mugenx.core.database.ProviderStateEntity
import com.rix.mugenx.core.providerapi.ContentProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/**
 * Registry of all ContentProviders: the ones downloaded by the user and loaded by
 * PluginLoader, with per-provider enabled state persisted in Room. A provider missing from the
 * state table is considered enabled.
 */

class ProviderRegistry(
    private val providerStateDao: ProviderStateDao,
    private val pluginLoader: PluginLoader,
) {
    fun all(): List<ContentProvider> = pluginLoader.loadedProviders.value

    fun get(providerId: String): ContentProvider? = all().firstOrNull { it.metadata.id == providerId }

    fun storageFor(providerId: String): KeyValueStorage = pluginLoader.storageFor(providerId)

    val installedLoaded: StateFlow<Boolean> get() = pluginLoader.installedLoaded

    fun enabledProvidersFlow(): Flow<List<ContentProvider>> =
        combine(providerStateDao.observeAll(), pluginLoader.loadedProviders) { states, loaded ->
            val disabledIds = states.filterNot { it.enabled }.map { it.providerId }.toSet()
            loaded.filterNot { it.metadata.id in disabledIds }
        }

    suspend fun setEnabled(providerId: String, enabled: Boolean) {
        providerStateDao.upsert(ProviderStateEntity(providerId, enabled))
    }

    fun providerToggleStatesFlow(): Flow<List<ProviderToggleState>> =
        combine(providerStateDao.observeAll(), pluginLoader.loadedProviders) { states, loaded ->
            val disabledIds = states.filterNot { it.enabled }.map { it.providerId }.toSet()
            loaded.map {
                ProviderToggleState(
                    id = it.metadata.id,
                    displayName = it.metadata.displayName,
                    enabled = it.metadata.id !in disabledIds,
                )
            }
        }
}

data class ProviderToggleState(val id: String, val displayName: String, val enabled: Boolean)
