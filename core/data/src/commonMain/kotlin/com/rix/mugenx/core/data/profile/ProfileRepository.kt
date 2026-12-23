package com.rix.mugenx.core.data.profile

import com.rix.mugenx.core.common.currentTimeMillis
import com.rix.mugenx.core.database.MAIN_PROFILE_ID
import com.rix.mugenx.core.database.ProfileDatabases
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * The people who use the app on this device. Each profile has its own library, progress, history,
 * searches, reminders and tracker logins; extensions, downloads and settings are shared. They work
 * without an account; with one, the cloud sync brings them to the other devices.
 */
class ProfileRepository(
    private val store: ProfileStore,
    private val databases: ProfileDatabases,
    private val dataStores: ProfileDataStores,
) {
    val profiles: Flow<List<Profile>> = store.profiles

    val activeProfile: Flow<Profile> =
        combine(store.profiles, store.activeProfileId) { list, id -> list.firstOrNull { it.id == id } ?: list.first() }.distinctUntilChanged()

    suspend fun current(): List<Profile> = store.current()

    suspend fun select(id: String) = store.setActive(id)

    @OptIn(ExperimentalUuidApi::class)
    suspend fun create(name: String, avatar: Int): Profile {
        val profile = Profile(Uuid.random().toHexString(), name.cleaned(), avatar, currentTimeMillis())
        store.save(profile)
        return profile
    }

    suspend fun edit(id: String, name: String, avatar: Int) {
        val profile = store.current().firstOrNull { it.id == id } ?: return
        store.save(profile.copy(name = name.cleaned(), avatar = avatar))
    }

    suspend fun restore(profile: Profile) {
        if (profile.isMain || ProfileDatabases.PROFILE_ID.matches(profile.id)) store.save(profile)
    }

    suspend fun delete(id: String) {
        store.remove(id)
        databases.clear(id)
        dataStores.clear(id)
    }

    suspend fun resetMain() = store.remove(MAIN_PROFILE_ID)

    private fun String.cleaned() = trim().replace(Regex("\\s+"), " ").take(MAX_NAME_LENGTH).ifEmpty { null }

    companion object {
        const val MAX_NAME_LENGTH = 24
    }
}
