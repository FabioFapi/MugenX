package com.rix.mugenx.core.data.profile

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.rix.mugenx.core.data.anilist.ANILIST_STORE_NAME
import com.rix.mugenx.core.data.kitsu.KITSU_STORE_NAME
import com.rix.mugenx.core.data.myanimelist.MYANIMELIST_STORE_NAME
import com.rix.mugenx.core.data.simkl.SIMKL_STORE_NAME
import com.rix.mugenx.core.database.ActiveProfileSource
import com.rix.mugenx.core.database.MAIN_PROFILE_ID
import com.rix.mugenx.core.network.PreferenceStoreFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * DataStores with a file per profile, such as the AniList, MyAnimeList, Kitsu and Simkl logins. The one [create]
 * gives follows the active profile; the main profile's file is the one from before there were profiles.
 */
class ProfileDataStores(
    private val factory: PreferenceStoreFactory,
    private val active: ActiveProfileSource,
) {
    private val lock = Mutex()
    private val files = mutableMapOf<String, DataStore<Preferences>>()

    fun create(name: String): DataStore<Preferences> {
        require(name in PERSONAL_STORES) { "$name is not a personal store" }
        return FollowingDataStore(name)
    }

    suspend fun clear(profileId: String) = PERSONAL_STORES.forEach { name -> of(name, profileId).edit { it.clear() } }

    private suspend fun of(name: String, profileId: String): DataStore<Preferences> = lock.withLock {
        val file = if (profileId == MAIN_PROFILE_ID) name else "${name}_$profileId"
        files.getOrPut(file) { factory.create(file) }
    }

    private inner class FollowingDataStore(private val name: String) : DataStore<Preferences> {
        @OptIn(ExperimentalCoroutinesApi::class)
        override val data: Flow<Preferences> = active.activeProfileId.flatMapLatest { of(name, it).data }

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            of(name, active.activeProfileId.first()).updateData(transform)
    }

    private companion object {
        val PERSONAL_STORES = listOf(ANILIST_STORE_NAME, MYANIMELIST_STORE_NAME, KITSU_STORE_NAME, SIMKL_STORE_NAME)
    }
}
