package com.rix.mugenx.core.data.profile

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.rix.mugenx.core.database.ActiveProfileSource
import com.rix.mugenx.core.database.MAIN_PROFILE_ID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@Serializable
data class Profile(
    val id: String,
    val name: String? = null,
    val avatar: Int = 0,
    val createdAtEpochMillis: Long = 0L,
    val showAdultContent: Boolean = false,
) {
    val isMain: Boolean get() = id == MAIN_PROFILE_ID
    val isCustomized: Boolean get() = !isMain || name != null || showAdultContent
}

const val PROFILE_STORE_NAME = "profiles"

/** The profiles of this device and the one in use, in a DataStore of their own. */
class ProfileStore(private val store: DataStore<Preferences>) : ActiveProfileSource {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(Profile.serializer())

    val profiles: Flow<List<Profile>> = store.data.map { it.shown() }.distinctUntilChanged()

    override val activeProfileId: Flow<String> = store.data
        .map { prefs -> prefs[ACTIVE]?.takeIf { id -> prefs.shown().any { it.id == id } } ?: MAIN_PROFILE_ID }
        .distinctUntilChanged()

    suspend fun setActive(id: String) {
        store.edit { it[ACTIVE] = id }
    }

    suspend fun save(profile: Profile) = update { list -> list.filterNot { it.id == profile.id } + profile }

    suspend fun remove(id: String) = update { list -> list.filterNot { it.id == id } }

    suspend fun current(): List<Profile> = store.data.first().profiles()

    private suspend fun update(change: (List<Profile>) -> List<Profile>) {
        store.edit { it[PROFILES] = json.encodeToString(serializer, change(it.profiles())) }
    }

    private fun Preferences.shown(): List<Profile> = runCatching { profiles() }.getOrDefault(listOf(Profile(MAIN_PROFILE_ID)))

    private fun Preferences.profiles(): List<Profile> {
        val saved = this[PROFILES]?.let { json.decodeFromString(serializer, it) }.orEmpty()
        val main = saved.firstOrNull { it.isMain } ?: Profile(MAIN_PROFILE_ID)
        return listOf(main) + saved.filterNot { it.isMain }.sortedWith(compareBy({ it.createdAtEpochMillis }, { it.id }))
    }

    private companion object {
        val PROFILES = stringPreferencesKey("profiles")
        val ACTIVE = stringPreferencesKey("active_profile")
    }
}
