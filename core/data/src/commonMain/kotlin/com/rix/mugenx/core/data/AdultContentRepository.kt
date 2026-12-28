package com.rix.mugenx.core.data

import com.rix.mugenx.core.data.profile.ProfileStore
import com.rix.mugenx.core.database.InstalledPluginDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first

/**
 * Whether the active profile sees 18+ content, off until it is turned on. The unit is the plugin:
 * while it is off, the sources of the plugins marked as adult are not offered and the titles saved
 * or watched from them are left out of the lists, without deleting anything. A source belongs to a
 * plugin when it has its id, or its id followed by ":" and the one of the source.
 */
class AdultContentRepository(
    private val profiles: ProfileStore,
    private val installedPlugins: InstalledPluginDao,
) {
    val shown: Flow<Boolean> = combine(profiles.profiles, profiles.activeProfileId) { list, id ->
        list.firstOrNull { it.id == id }?.showAdultContent == true
    }.distinctUntilChanged()

    val hiddenSources: Flow<HiddenSources>
        get() = combine(shown, installedPlugins.observeAll()) { shown, plugins ->
            HiddenSources(if (shown) emptySet() else plugins.filter { it.nsfw }.mapTo(mutableSetOf()) { it.providerId })
        }.distinctUntilChanged()

    suspend fun setShown(shown: Boolean) {
        val id = profiles.activeProfileId.first()
        val profile = profiles.current().firstOrNull { it.id == id } ?: return
        profiles.save(profile.copy(showAdultContent = shown))
    }
}

data class HiddenSources(private val pluginIds: Set<String> = emptySet()) {
    operator fun contains(providerId: String): Boolean =
        pluginIds.any { providerId == it || providerId.startsWith("$it:") }
}

internal interface DeclaresAdultContent {
    val adultContent: Boolean
}
